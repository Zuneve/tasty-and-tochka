package ru.gusev.tastyandtochka.client.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

const val MAX_QUANTITY = 99

data class CartLine(
    val product: Product,
    val quantity: Int,
) {
    val totalInKopecks: Long get() = product.priceInKopecks * quantity
}

val List<CartLine>.totalInKopecks: Long get() = sumOf { it.totalInKopecks }
val List<CartLine>.count: Int get() = sumOf { it.quantity }

/** The cart lives for the whole app session and is shared by the menu and cart screens. */
class Cart {
    private val mutableLines = MutableStateFlow<List<CartLine>>(emptyList())
    val lines: StateFlow<List<CartLine>> = mutableLines.asStateFlow()

    fun add(product: Product) {
        if (!product.available) return
        mutableLines.update { lines ->
            val line = lines.firstOrNull { it.product.id == product.id }
            when {
                line == null -> lines + CartLine(product, 1)
                line.quantity >= MAX_QUANTITY -> lines
                else -> lines.map { if (it === line) it.copy(quantity = it.quantity + 1) else it }
            }
        }
    }

    fun decrease(productId: String) {
        mutableLines.update { lines ->
            lines.mapNotNull { if (it.product.id == productId) it.copy(quantity = it.quantity - 1).takeIf { l -> l.quantity > 0 } else it }
        }
    }

    fun remove(productIds: Set<String>) {
        mutableLines.update { lines -> lines.filter { it.product.id !in productIds } }
    }

    fun clear() {
        mutableLines.value = emptyList()
    }
}
