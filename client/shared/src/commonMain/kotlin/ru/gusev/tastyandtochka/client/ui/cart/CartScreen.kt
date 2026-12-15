package ru.gusev.tastyandtochka.client.ui.cart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import ru.gusev.tastyandtochka.client.data.totalInKopecks
import ru.gusev.tastyandtochka.client.ui.components.QuantityStepper
import ru.gusev.tastyandtochka.client.ui.formatPrice
import ru.gusev.tastyandtochka.client.ui.orderMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartScreen(
    onBack: () -> Unit,
    onOrderCreated: (String) -> Unit,
    viewModel: CartViewModel = viewModel { CartViewModel(AppContainer.api, AppContainer.cart, AppContainer.orderIds) },
) {
    val state by viewModel.state.collectAsState()
    val lines by viewModel.lines.collectAsState()

    LaunchedEffect(state.createdOrderId) { state.createdOrderId?.let(onOrderCreated) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Корзина") },
                navigationIcon = { TextButton(onClick = onBack, enabled = !state.submitting) { Text("← Назад") } },
            )
        },
        bottomBar = {
            if (lines.isNotEmpty()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Итого", style = MaterialTheme.typography.titleMedium)
                        Text(formatPrice(lines.totalInKopecks), style = MaterialTheme.typography.titleMedium)
                    }
                    Button(onClick = viewModel::submit, enabled = !state.submitting, modifier = Modifier.fillMaxWidth()) {
                        if (state.submitting) {
                            CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp)
                            Text("Отправляем заказ…")
                        } else {
                            Text(if (state.error != null) "Попробовать ещё раз" else "Оформить заказ")
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (lines.isEmpty()) {
            EmptyCart(Modifier.padding(padding), onBack)
        } else {
            val names = lines.associate { it.product.id to it.product.name }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.error?.let { error ->
                    item {
                        ErrorCard(
                            message = error.orderMessage(names),
                            action = if (error.productIds.isNotEmpty()) "Убрать из корзины" else null,
                            onAction = viewModel::removeRejected,
                        )
                    }
                }
                items(lines, key = { it.product.id }) { line ->
                    CartLineCard(
                        line = line,
                        rejected = state.error?.productIds?.contains(line.product.id) == true,
                        enabled = !state.submitting,
                        onIncrease = { viewModel.increase(line) },
                        onDecrease = { viewModel.decrease(line) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CartLineCard(
    line: CartLine,
    rejected: Boolean,
    enabled: Boolean,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = if (rejected) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
            ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(line.product.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(formatPrice(line.totalInKopecks), style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatPrice(line.product.priceInKopecks)} за штуку",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                QuantityStepper(line.quantity, onDecrease, onIncrease, canIncrease = line.quantity < MAX_QUANTITY, enabled = enabled)
            }
            if (line.quantity >= MAX_QUANTITY) {
                Text("Не больше $MAX_QUANTITY штук в одном заказе", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    action: String?,
    onAction: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            if (action != null) OutlinedButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun EmptyCart(
    modifier: Modifier,
    onBack: () -> Unit,
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Корзина пуста. Добавьте что-нибудь из меню.", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            TextButton(onClick = onBack) { Text("Перейти в меню") }
        }
    }
}
