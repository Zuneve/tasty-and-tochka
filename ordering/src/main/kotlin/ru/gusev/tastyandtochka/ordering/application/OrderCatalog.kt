package ru.gusev.tastyandtochka.ordering.application

import java.util.UUID

interface OrderCatalog {
    suspend fun findProducts(ids: Set<UUID>): List<ProductForOrder>
}

data class ProductForOrder(
    val id: UUID,
    val name: String,
    val priceInKopecks: Long,
    val available: Boolean,
)
