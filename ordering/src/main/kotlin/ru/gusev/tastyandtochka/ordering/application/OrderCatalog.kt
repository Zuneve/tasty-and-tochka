package ru.gusev.tastyandtochka.ordering.application

import reactor.core.publisher.Mono
import java.util.UUID

interface OrderCatalog {
    fun findProducts(ids: Set<UUID>): Mono<List<ProductForOrder>>
}

data class ProductForOrder(val id: UUID, val name: String, val priceInKopecks: Long, val available: Boolean)
