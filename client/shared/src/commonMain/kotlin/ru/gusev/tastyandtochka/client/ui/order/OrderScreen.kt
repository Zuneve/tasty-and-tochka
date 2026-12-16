package ru.gusev.tastyandtochka.client.ui.order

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.gusev.tastyandtochka.client.AppContainer
import ru.gusev.tastyandtochka.client.data.Order
import ru.gusev.tastyandtochka.client.ui.cancelMessage
import ru.gusev.tastyandtochka.client.ui.formatPrice
import ru.gusev.tastyandtochka.client.ui.formatTime
import ru.gusev.tastyandtochka.client.ui.shortOrderNumber
import ru.gusev.tastyandtochka.client.ui.statusLabel
import ru.gusev.tastyandtochka.client.ui.userMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderScreen(
    orderId: String,
    onBack: () -> Unit,
    viewModel: OrderViewModel = viewModel(key = orderId) { OrderViewModel(AppContainer.api, orderId) },
) {
    val state by viewModel.state.collectAsState()
    var confirmCancel by remember { mutableStateOf(false) }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Отменить заказ?") },
            text = { Text("Заказ ${shortOrderNumber(orderId)} будет отменён. Вернуть его после этого нельзя.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    viewModel.cancelOrder()
                }) { Text("Да, отменить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Не отменять") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Заказ ${shortOrderNumber(orderId)}") },
                navigationIcon = { TextButton(onClick = onBack) { Text("← Назад") } },
                actions = { TextButton(onClick = viewModel::load, enabled = !state.loading) { Text("Обновить") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            val order = state.order
            when {
                order != null ->
                    OrderDetails(
                        order = order,
                        state = state,
                        onCancel = { confirmCancel = true },
                    )
                state.error != null ->
                    Message(
                        "${state.error!!.userMessage()} Заказ не потерян: он уже сохранён на сервере.",
                        action = "Повторить",
                        onAction = viewModel::load,
                    )
                else -> Message("Загружаем заказ…")
            }
        }
    }
}

@Composable
private fun OrderDetails(
    order: Order,
    state: OrderState,
    onCancel: () -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.cancelError?.let { error ->
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        error.cancelMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Статус", style = MaterialTheme.typography.labelLarge)
                    Text(statusLabel(order.status), style = MaterialTheme.typography.headlineSmall)
                    Text("Оформлен ${formatTime(order.createdAt)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(order.items, key = { it.productId }) { item ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(item.productName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${item.quantity} × ${formatPrice(item.unitPriceInKopecks)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(formatPrice(item.totalPriceInKopecks), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Итого", style = MaterialTheme.typography.titleMedium)
                Text(formatPrice(order.totalPriceInKopecks), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (state.history.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    Text("История", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Обновляется с небольшой задержкой: если события нет, нажмите «Обновить».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.history, key = { it.eventId }) { event ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(statusLabel(event.status), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        formatTime(event.occurredAt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (state.canCancel) {
            item {
                OutlinedButton(onClick = onCancel, enabled = !state.cancelling, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    if (state.cancelling) {
                        CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp)
                        Text("Отменяем…")
                    } else {
                        Text("Отменить заказ", color = MaterialTheme.colorScheme.error)
                    }
                }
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
