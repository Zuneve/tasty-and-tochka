package ru.gusev.tastyandtochka.client.ui.order

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.gusev.tastyandtochka.client.data.ApiException
import ru.gusev.tastyandtochka.client.data.FailureKind
import ru.gusev.tastyandtochka.client.data.HistoryEvent
import ru.gusev.tastyandtochka.client.data.Order
import ru.gusev.tastyandtochka.client.data.TastyApi

data class OrderState(
    val order: Order? = null,
    val history: List<HistoryEvent> = emptyList(),
    val loading: Boolean = true,
    val error: ApiException? = null,
    val cancelling: Boolean = false,
    val cancelError: ApiException? = null,
) {
    val canCancel: Boolean get() = order?.status == "CREATED"
}

class OrderViewModel(
    private val api: TastyApi,
    private val orderId: String,
) : ViewModel() {
    private val mutableState = MutableStateFlow(OrderState())
    val state: StateFlow<OrderState> = mutableState.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        job?.cancel()
        mutableState.update { it.copy(loading = true, error = null) }
        job =
            viewModelScope.launch {
                try {
                    val (order, history) =
                        coroutineScope {
                            val order = async { api.order(orderId) }
                            // History is filled asynchronously on the server, so it may trail the order a little.
                            val history = async { runCatching { api.history(orderId) }.getOrDefault(null) }
                            order.await() to history.await()
                        }
                    mutableState.update { it.copy(order = order, history = history ?: it.history, loading = false) }
                } catch (failure: ApiException) {
                    mutableState.update { it.copy(loading = false, error = failure) }
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    mutableState.update { it.copy(loading = false, error = ApiException(FailureKind.SERVER, cause = failure)) }
                }
            }
    }

    fun cancelOrder() {
        // Same guard as checkout: set synchronously, so a second tap cannot send a second request.
        if (mutableState.value.cancelling || !mutableState.value.canCancel) return
        mutableState.update { it.copy(cancelling = true, cancelError = null) }
        viewModelScope.launch {
            try {
                val order = api.cancelOrder(orderId)
                mutableState.update { it.copy(order = order, cancelling = false) }
                load()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                val error = failure as? ApiException ?: ApiException(FailureKind.SERVER, cause = failure)
                mutableState.update { it.copy(cancelling = false, cancelError = error) }
                // Unknown outcome or a conflict: re-read the real status instead of guessing.
                if (error.kind == FailureKind.TIMEOUT || error.code == "ORDER_STATUS_CONFLICT" || error.code == "INVALID_ORDER_STATUS_TRANSITION") load()
            }
        }
    }

    fun dismissCancelError() = mutableState.update { it.copy(cancelError = null) }
}
