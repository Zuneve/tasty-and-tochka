package ru.gusev.tastyandtochka.ordering.infrastructure.grpc

import io.grpc.ManagedChannel
import io.grpc.ManagedChannelBuilder
import io.grpc.Metadata
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.stub.MetadataUtils
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component
import ru.gusev.tastyandtochka.contracts.catalog.v1.CatalogGrpcKt
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsRequest
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsResponse
import ru.gusev.tastyandtochka.contracts.catalog.v1.grpcRequestIdKey
import ru.gusev.tastyandtochka.ordering.api.CatalogTimeoutException
import ru.gusev.tastyandtochka.ordering.api.CatalogUnavailableException
import ru.gusev.tastyandtochka.ordering.api.ProductsNotFoundException
import ru.gusev.tastyandtochka.ordering.application.OrderCatalog
import ru.gusev.tastyandtochka.ordering.application.ProductForOrder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

@Configuration
class CatalogChannelConfiguration {
    @Bean(destroyMethod = "shutdown")
    fun catalogChannel(
        @Value("\${catalog.grpc.host}") host: String,
        @Value("\${catalog.grpc.port}") port: Int,
    ): ManagedChannel =
        ManagedChannelBuilder
            .forAddress(host, port)
            .usePlaintext()
            .disableRetry()
            .build()
}

@Component
class GrpcOrderCatalog(
    channel: ManagedChannel,
    @Value("\${catalog.grpc.deadline-ms:500}") private val deadline: Long,
    @Value("\${catalog.grpc.budget-ms:1200}") private val budget: Long,
) : OrderCatalog {
    private val stub = CatalogGrpcKt.CatalogCoroutineStub(channel)

    override suspend fun findProducts(ids: Set<UUID>): List<ProductForOrder> {
        val request = GetProductsRequest.newBuilder().addAllProductIds(ids.map(UUID::toString)).build()
        val response =
            try {
                withTimeoutOrNull(budget) {
                    try {
                        call(request)
                    } catch (failure: StatusException) {
                        if (failure.status.code != Status.Code.UNAVAILABLE) throw failure
                        delay(100)
                        call(request)
                    }
                } ?: throw CatalogTimeoutException()
            } catch (failure: StatusException) {
                throw when (failure.status.code) {
                    Status.Code.DEADLINE_EXCEEDED -> CatalogTimeoutException(failure)
                    Status.Code.UNAVAILABLE -> CatalogUnavailableException(failure)
                    else -> failure
                }
            }
        if (response.missingProductIdsCount > 0) {
            throw ProductsNotFoundException(response.missingProductIdsList.mapTo(HashSet(), UUID::fromString))
        }
        return response.productsList.map { product ->
            ProductForOrder(UUID.fromString(product.id), product.name, product.priceInKopecks, product.available)
        }
    }

    private suspend fun call(request: GetProductsRequest): GetProductsResponse {
        val requestId = coroutineContext[CoroutineName]?.name
        val headers = Metadata().apply { requestId?.let { put(grpcRequestIdKey, it) } }
        return stub
            .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
            .withDeadlineAfter(deadline, TimeUnit.MILLISECONDS)
            .getProductsForOrder(request)
    }
}
