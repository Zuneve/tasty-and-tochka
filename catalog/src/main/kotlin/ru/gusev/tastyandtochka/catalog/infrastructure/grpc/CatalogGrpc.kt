package ru.gusev.tastyandtochka.catalog.infrastructure.grpc

import io.grpc.Metadata
import io.grpc.Server
import io.grpc.ServerBuilder
import io.grpc.ServerCall
import io.grpc.Status
import io.grpc.kotlin.CoroutineContextServerInterceptor
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.SmartLifecycle
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import ru.gusev.tastyandtochka.catalog.application.CatalogService
import ru.gusev.tastyandtochka.contracts.catalog.v1.CatalogGrpcKt
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsRequest
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsResponse
import ru.gusev.tastyandtochka.contracts.catalog.v1.ProductSnapshot
import ru.gusev.tastyandtochka.contracts.catalog.v1.grpcRequestIdKey
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.coroutineContext

@Configuration
class CatalogGrpc {
    @Bean(destroyMethod = "shutdownNow")
    fun catalogGrpcServer(
        catalog: CatalogService,
        @Value("\${catalog.grpc.port}") port: Int,
    ) = ServerBuilder
        .forPort(port)
        .intercept(RequestIdInterceptor)
        .addService(CatalogRpc(catalog))
        .build()

    @Bean
    fun catalogGrpcLifecycle(server: Server): SmartLifecycle =
        object : SmartLifecycle {
            private var started = false

            override fun isRunning() = started && !server.isShutdown

            override fun start() {
                server.start()
                started = true
            }

            override fun stop() {
                if (!server.shutdown().awaitTermination(5, TimeUnit.SECONDS)) server.shutdownNow()
            }
        }
}

private object RequestIdInterceptor : CoroutineContextServerInterceptor() {
    override fun coroutineContext(
        call: ServerCall<*, *>,
        headers: Metadata,
    ): CoroutineContext {
        val requestId = headers.get(grpcRequestIdKey) ?: return EmptyCoroutineContext
        return CoroutineName(requestId)
    }
}

private class CatalogRpc(
    private val catalog: CatalogService,
) : CatalogGrpcKt.CatalogCoroutineImplBase() {
    private val logger = LoggerFactory.getLogger(javaClass)

    override suspend fun getProductsForOrder(request: GetProductsRequest): GetProductsResponse {
        logger.debug("GetProductsForOrder requestId={} products={}", coroutineContext[CoroutineName]?.name, request.productIdsCount)
        val ids =
            try {
                require(request.productIdsCount <= 100)
                request.productIdsList.map(UUID::fromString).toSet()
            } catch (_: IllegalArgumentException) {
                throw Status.INVALID_ARGUMENT.withDescription("Expected at most 100 product UUIDs").asException()
            }
        val foundProducts = catalog.findProducts(ids)
        val products =
            coroutineScope {
                val snapshots =
                    foundProducts.map { product ->
                        async(Dispatchers.Default) {
                            ProductSnapshot
                                .newBuilder()
                                .setId(product.id.toString())
                                .setName(product.name)
                                .setPriceInKopecks(product.priceInKopecks)
                                .setAvailable(product.available)
                                .build()
                        }
                    }
                snapshots.awaitAll()
            }
        val foundIds = foundProducts.mapTo(HashSet()) { product -> product.id }
        val missingIds = (ids - foundIds).map(UUID::toString)
        return GetProductsResponse
            .newBuilder()
            .addAllProducts(products)
            .addAllMissingProductIds(missingIds)
            .build()
    }
}
