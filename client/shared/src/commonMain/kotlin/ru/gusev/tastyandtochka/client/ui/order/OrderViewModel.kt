package ru.gusev.tastyandtochka.client.ui.order

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.gusev.tastyandtochka.client.data.ApiException
import ru.gusev.tastyandtochka.client.data.FailureKind
import ru.gusev.tastyandtochka.client.data.Order
import ru.gusev.tastyandtochka.client.data.TastyApi

data class OrderState(
    val order: Order? = null,
    val loading: Boolean = true,
    val error: ApiException? = null,
)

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
                    val order = api.order(orderId)
                    mutableState.update { it.copy(order = order, loading = false) }
                } catch (failure: ApiException) {
                    mutableState.update { it.copy(loading = false, error = failure) }
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    mutableState.update { it.copy(loading = false, error = ApiException(FailureKind.SERVER, cause = failure)) }
                }
            }
    }
}
