package ru.gusev.tastyandtochka.client.ui.menu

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
import ru.gusev.tastyandtochka.client.data.Cart
import ru.gusev.tastyandtochka.client.data.CartLine
import ru.gusev.tastyandtochka.client.data.Category
import ru.gusev.tastyandtochka.client.data.FailureKind
import ru.gusev.tastyandtochka.client.data.Product
import ru.gusev.tastyandtochka.client.data.TastyApi

data class MenuState(
    val categories: List<Category> = emptyList(),
    val products: List<Product> = emptyList(),
    val selectedCategoryId: String? = null,
    val loading: Boolean = true,
    val error: ApiException? = null,
) {
    val visibleProducts: List<Product>
        get() = if (selectedCategoryId == null) products else products.filter { it.categoryId == selectedCategoryId }
}

class MenuViewModel(
    private val api: TastyApi,
    private val cart: Cart,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MenuState())
    val state: StateFlow<MenuState> = mutableState.asStateFlow()
    val cartLines: StateFlow<List<CartLine>> = cart.lines

    init {
        load()
    }

    private var loadJob: Job? = null

    fun load() {
        loadJob?.cancel()
        mutableState.update { it.copy(loading = true, error = null) }
        loadJob =
            viewModelScope.launch {
                try {
                    val (categories, products) =
                        coroutineScope {
                            val categories = async { api.categories() }
                            val products = async { api.products() }
                            categories.await() to products.await()
                        }
                    mutableState.update { it.copy(categories = categories, products = products, loading = false) }
                } catch (failure: ApiException) {
                    mutableState.update { it.copy(loading = false, error = failure) }
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    mutableState.update { it.copy(loading = false, error = ApiException(FailureKind.SERVER, cause = failure)) }
                }
            }
    }

    fun selectCategory(id: String?) {
        mutableState.update { it.copy(selectedCategoryId = id) }
    }

    fun add(product: Product) = cart.add(product)

    fun decrease(product: Product) = cart.decrease(product.id)
}
