package ru.gusev.tastyandtochka.client.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.gusev.tastyandtochka.client.AppContainer
import ru.gusev.tastyandtochka.client.data.CartLine
import ru.gusev.tastyandtochka.client.data.MAX_QUANTITY
import ru.gusev.tastyandtochka.client.data.Product
import ru.gusev.tastyandtochka.client.data.count
import ru.gusev.tastyandtochka.client.data.totalInKopecks
import ru.gusev.tastyandtochka.client.ui.components.QuantityStepper
import ru.gusev.tastyandtochka.client.ui.formatPrice
import ru.gusev.tastyandtochka.client.ui.userMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    onOpenCart: () -> Unit,
    onOpenOrders: () -> Unit,
    viewModel: MenuViewModel = viewModel { MenuViewModel(AppContainer.api, AppContainer.cart) },
) {
    val state by viewModel.state.collectAsState()
    val cart by viewModel.cartLines.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Меню") },
                actions = {
                    TextButton(onClick = onOpenOrders) { Text("Заказы") }
                    TextButton(onClick = viewModel::load, enabled = !state.loading) { Text("Обновить") }
                },
            )
        },
        bottomBar = {
            if (cart.isNotEmpty()) {
                Button(
                    onClick = onOpenCart,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text("Корзина · ${cart.count} · ${formatPrice(cart.totalInKopecks)}") }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.categories.isNotEmpty()) {
                CategoryChips(state, onSelect = viewModel::selectCategory)
            }
            val products = state.visibleProducts
            when {
                state.products.isEmpty() && state.error != null ->
                    Message(state.error!!.userMessage(), action = "Повторить", onAction = viewModel::load)
                state.products.isEmpty() && state.loading -> Message("Загружаем меню…")
                state.products.isEmpty() -> Message("Меню пока пустое. Загляните позже.", action = "Обновить", onAction = viewModel::load)
                products.isEmpty() ->
                    Message("В этой категории пока ничего нет.", action = "Показать всё", onAction = { viewModel.selectCategory(null) })
                else ->
                    ProductList(
                        products = products,
                        cart = cart,
                        onAdd = viewModel::add,
                        onDecrease = viewModel::decrease,
                    )
            }
        }
    }
}

@Composable
private fun CategoryChips(
    state: MenuState,
    onSelect: (String?) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { FilterChip(selected = state.selectedCategoryId == null, onClick = { onSelect(null) }, label = { Text("Все") }) }
        items(state.categories, key = { it.id }) { category ->
            FilterChip(
                selected = state.selectedCategoryId == category.id,
                onClick = { onSelect(category.id) },
                label = { Text(category.name) },
            )
        }
    }
}

@Composable
private fun ProductList(
    products: List<Product>,
    cart: List<CartLine>,
    onAdd: (Product) -> Unit,
    onDecrease: (Product) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(products, key = { it.id }) { product ->
            ProductCard(
                product = product,
                quantity = cart.firstOrNull { it.product.id == product.id }?.quantity ?: 0,
                onAdd = { onAdd(product) },
                onDecrease = { onDecrease(product) },
            )
        }
    }
}

@Composable
private fun ProductCard(
    product: Product,
    quantity: Int,
    onAdd: () -> Unit,
    onDecrease: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    product.description?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(formatPrice(product.priceInKopecks), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp))
            }
            when {
                !product.available ->
                    Text("Нет в наличии", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                quantity == 0 -> OutlinedButton(onClick = onAdd) { Text("В корзину") }
                else -> QuantityStepper(quantity, onDecrease = onDecrease, onIncrease = onAdd, canIncrease = quantity < MAX_QUANTITY)
            }
        }
    }
}

@Composable
private fun Message(
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}
