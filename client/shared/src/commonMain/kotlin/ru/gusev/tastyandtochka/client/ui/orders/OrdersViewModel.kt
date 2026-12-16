package ru.gusev.tastyandtochka.client.ui.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.gusev.tastyandtochka.client.data.ApiException
import ru.gusev.tastyandtochka.client.data.Order
import ru.gusev.tastyandtochka.client.data.OrderIdStore
import ru.gusev.tastyandtochka.client.data.TastyApi

/** A remembered order id and, if the server answered, the order itself. */
data class OrderRow(
    val id: String,
    val order: Order?,
)

data class OrdersState(
    val rows: List<OrderRow> = emptyList(),
    val loading: Boolean = true,
    val unreachable: Boolean = false,
    val empty: Boolean = false,
)

class OrdersViewModel(
    private val api: TastyApi,
    private val store: OrderIdStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(OrdersState())
    val state: StateFlow<OrdersState> = mutableState.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        job?.cancel()
        val ids = store.ids.value
        if (ids.isEmpty()) {
            mutableState.value = OrdersState(loading = false, empty = true)
            return
        }
        mutableState.update { it.copy(loading = true, unreachable = false, empty = false) }
        job =
            viewModelScope.launch {
                val rows =
                    coroutineScope {
                        ids
                            .map { id ->
                                async {
                                    try {
                                        OrderRow(id, api.order(id))
                                    } catch (failure: ApiException) {
                                        // The server no longer knows this order (e.g. its database was reset): forget it.
                                        if (failure.status == 404) store.remove(id)
                                        OrderRow(id, null)
                                    } catch (failure: CancellationException) {
                                        throw failure
                                    } catch (failure: Exception) {
                                        OrderRow(id, null)
                                    }
                                }
                            }.awaitAll()
                    }
                val known = rows.filter { it.id in store.ids.value }
                mutableState.value =
                    OrdersState(
                        rows = known,
                        loading = false,
                        unreachable = known.isNotEmpty() && known.all { it.order == null },
                        empty = known.isEmpty(),
                    )
            }
    }
}
