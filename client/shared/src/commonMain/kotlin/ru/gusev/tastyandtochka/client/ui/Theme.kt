package ru.gusev.tastyandtochka.client.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val colors =
    lightColorScheme(
        primary = Color(0xFF9A4A24),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDBCB),
        onPrimaryContainer = Color(0xFF351000),
        background = Color(0xFFFFFBF8),
        onBackground = Color(0xFF201A17),
        surface = Color(0xFFFFFBF8),
        onSurface = Color(0xFF201A17),
        secondaryContainer = Color(0xFFFFDBCB),
        onSecondaryContainer = Color(0xFF351000),
        surfaceVariant = Color(0xFFF5DED4),
        onSurfaceVariant = Color(0xFF52443C),
        error = Color(0xFFBA1A1A),
    )

@Composable
fun TastyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
