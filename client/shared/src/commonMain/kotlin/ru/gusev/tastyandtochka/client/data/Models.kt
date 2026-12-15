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
