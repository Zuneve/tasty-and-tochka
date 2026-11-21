package ru.gusev.tastyandtochka.ordering.infrastructure.grpc

import io.grpc.ManagedChannel
import io.grpc.ManagedChannelBuilder
import kotlinx.coroutines.reactor.mono
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component
import ru.gusev.tastyandtochka.contracts.catalog.v1.CatalogGrpcKt
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsRequest
import ru.gusev.tastyandtochka.ordering.application.OrderCatalog
import ru.gusev.tastyandtochka.ordering.application.ProductForOrder
import java.util.UUID
import java.util.concurrent.TimeUnit

@Configuration
class CatalogChannelConfiguration {
    @Bean(destroyMethod = "shutdownNow")
    fun catalogChannel(@Value("\${catalog.grpc.host}") host: String, @Value("\${catalog.grpc.port}") port: Int): ManagedChannel =
        ManagedChannelBuilder.forAddress(host, port).usePlaintext().disableRetry().build()
}

@Component
class GrpcOrderCatalog(channel: ManagedChannel) : OrderCatalog {
    private val stub = CatalogGrpcKt.CatalogCoroutineStub(channel)

    override fun findProducts(ids: Set<UUID>) = mono {
        val request = GetProductsRequest.newBuilder().addAllProductIds(ids.map(UUID::toString)).build()
        stub.withDeadlineAfter(1, TimeUnit.SECONDS).getProductsForOrder(request).productsList.map { product ->
            ProductForOrder(UUID.fromString(product.id), product.name, product.priceInKopecks, product.available)
        }
    }
}
