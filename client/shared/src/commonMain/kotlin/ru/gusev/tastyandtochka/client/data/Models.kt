package ru.gusev.tastyandtochka.client.data

import kotlinx.serialization.Serializable

@Serializable
data class Category(
    val id: String,
    val name: String,
)

@Serializable
data class Product(
    val id: String,
    val categoryId: String,
    val name: String,
    val description: String? = null,
    val priceInKopecks: Long,
    val available: Boolean,
)

@Serializable
data class RequestedItem(
    val productId: String,
    val quantity: Int,
)

@Serializable
data class CreateOrderRequest(
    val items: List<RequestedItem>,
)

@Serializable
data class OrderItem(
    val productId: String,
    val productName: String,
    val unitPriceInKopecks: Long,
    val quantity: Int,
    val totalPriceInKopecks: Long,
)

@Serializable
data class Order(
    val id: String,
    val status: String,
    val createdAt: String,
    val totalPriceInKopecks: Long,
    val items: List<OrderItem>,
)
