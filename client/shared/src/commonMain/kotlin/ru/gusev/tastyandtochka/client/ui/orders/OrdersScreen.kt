package ru.gusev.tastyandtochka.client.ui.orders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import ru.gusev.tastyandtochka.client.ui.formatPrice
import ru.gusev.tastyandtochka.client.ui.formatTime
import ru.gusev.tastyandtochka.client.ui.shortOrderNumber
import ru.gusev.tastyandtochka.client.ui.statusLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit,
    viewModel: OrdersViewModel = viewModel { OrdersViewModel(AppContainer.api, AppContainer.orderIds) },
) {
    val state by viewModel.state.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Мои заказы") },
                navigationIcon = { TextButton(onClick = onBack) { Text("← Назад") } },
                actions = { TextButton(onClick = viewModel::load, enabled = !state.loading) { Text("Обновить") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                state.empty -> Message("Вы пока ничего не заказывали.", action = "Перейти в меню", onAction = onBack)
                state.unreachable ->
                    Message(
                        "Не получилось загрузить заказы. Проверьте связь с сервером: сами заказы не потеряны.",
                        action = "Повторить",
                        onAction = viewModel::load,
                    )
                state.rows.isEmpty() -> Message("Загружаем заказы…")
                else ->
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.rows, key = { it.id }) { row ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { onOpenOrder(row.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Заказ ${shortOrderNumber(row.id)}", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            row.order?.let { "${statusLabel(it.status)} · ${formatTime(it.createdAt)}" } ?: "Не удалось загрузить",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    row.order?.let { Text(formatPrice(it.totalPriceInKopecks), style = MaterialTheme.typography.titleMedium) }
                                }
                            }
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
