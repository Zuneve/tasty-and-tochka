package ru.gusev.tastyandtochka.client.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun QuantityStepper(
    quantity: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    canIncrease: Boolean = true,
    enabled: Boolean = true,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = onDecrease,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = "Убрать одну штуку" },
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            "$quantity",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 28.dp),
        )
        FilledTonalIconButton(
            onClick = onIncrease,
            enabled = enabled && canIncrease,
            modifier = Modifier.semantics { contentDescription = "Добавить ещё одну штуку" },
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}
