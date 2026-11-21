package ru.gusev.tastyandtochka.catalog.infrastructure.grpc

import io.grpc.ServerBuilder
import io.grpc.Status
import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import ru.gusev.tastyandtochka.catalog.application.CatalogService
import ru.gusev.tastyandtochka.contracts.catalog.v1.CatalogGrpcKt
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsRequest
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsResponse
import ru.gusev.tastyandtochka.contracts.catalog.v1.ProductSnapshot
import java.util.UUID

@Configuration
class CatalogGrpc {
    @Bean(initMethod = "start", destroyMethod = "shutdownNow")
    fun catalogGrpcServer(catalog: CatalogService, @Value("\${catalog.grpc.port}") port: Int) =
        ServerBuilder.forPort(port).addService(CatalogRpc(catalog)).build()
}

private class CatalogRpc(private val catalog: CatalogService) : CatalogGrpcKt.CatalogCoroutineImplBase() {
    override suspend fun getProductsForOrder(request: GetProductsRequest): GetProductsResponse {
        val ids = try {
            require(request.productIdsCount <= 100)
            request.productIdsList.map(UUID::fromString).toSet()
        } catch (_: IllegalArgumentException) {
            throw Status.INVALID_ARGUMENT.withDescription("Expected at most 100 product UUIDs").asException()
        }
        val products = catalog.findProducts(ids).awaitSingle().map { product ->
            ProductSnapshot.newBuilder().setId(product.id.toString()).setName(product.name)
                .setPriceInKopecks(product.priceInKopecks).setAvailable(product.available).build()
        }
        return GetProductsResponse.newBuilder().addAllProducts(products).build()
    }
}
