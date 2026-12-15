package ru.gusev.tastyandtochka.client

import androidx.compose.runtime.Composable
import ru.gusev.tastyandtochka.client.ui.TastyTheme
import ru.gusev.tastyandtochka.client.ui.menu.MenuScreen

@Composable
fun App() {
    TastyTheme { MenuScreen() }
}
