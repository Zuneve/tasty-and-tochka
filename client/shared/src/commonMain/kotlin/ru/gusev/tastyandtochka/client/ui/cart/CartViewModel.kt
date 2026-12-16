package ru.gusev.tastyandtochka.client.ui.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.gusev.tastyandtochka.client.data.ApiException
import ru.gusev.tastyandtochka.client.data.Cart
import ru.gusev.tastyandtochka.client.data.CartLine
import ru.gusev.tastyandtochka.client.data.FailureKind
import ru.gusev.tastyandtochka.client.data.OrderIdStore
import ru.gusev.tastyandtochka.client.data.RequestedItem
import ru.gusev.tastyandtochka.client.data.TastyApi

data class CartState(
    val submitting: Boolean = false,
    val error: ApiException? = null,
    val createdOrderId: String? = null,
)

class CartViewModel(
    private val api: TastyApi,
    private val cart: Cart,
    private val orderIds: OrderIdStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CartState())
    val state: StateFlow<CartState> = mutableState.asStateFlow()
    val lines: StateFlow<List<CartLine>> = cart.lines

    fun increase(line: CartLine) = cart.add(line.product)

    fun decrease(line: CartLine) = cart.decrease(line.product.id)

    /** Drops the products the server said are not orderable, so the rest of the cart can be sent. */
    fun removeRejected() {
        val ids = mutableState.value.error?.productIds.orEmpty().toSet()
        cart.remove(ids)
        mutableState.update { it.copy(error = null) }
    }

    fun submit() {
        // Checked and set synchronously on the main thread: a second tap cannot start a second request.
        if (mutableState.value.submitting) return
        val items = cart.lines.value.map { RequestedItem(it.product.id, it.quantity) }
        if (items.isEmpty()) return
        mutableState.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            // Leaving the screen must not cancel a request the server may already be processing.
            val result = withContext(NonCancellable) { runCatching { api.createOrder(items) } }
            result
                .onSuccess { order ->
                    orderIds.add(order.id)
                    cart.clear()
                    mutableState.update { it.copy(submitting = false, createdOrderId = order.id) }
                }.onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    val error = failure as? ApiException ?: ApiException(FailureKind.SERVER, cause = failure)
                    mutableState.update { it.copy(submitting = false, error = error) }
                }
        }
    }
}
