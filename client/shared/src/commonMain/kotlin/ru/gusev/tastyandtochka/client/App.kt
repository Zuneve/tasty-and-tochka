package ru.gusev.tastyandtochka.client

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import ru.gusev.tastyandtochka.client.ui.TastyTheme
import ru.gusev.tastyandtochka.client.ui.cart.CartScreen
import ru.gusev.tastyandtochka.client.ui.menu.MenuScreen
import ru.gusev.tastyandtochka.client.ui.order.OrderScreen

@Serializable
private object MenuRoute

@Serializable
private object CartRoute

@Serializable
private data class OrderRoute(
    val id: String,
)

@Composable
fun App() {
    TastyTheme {
        val navController = rememberNavController()
        NavHost(navController, startDestination = MenuRoute) {
            composable<MenuRoute> { MenuScreen(onOpenCart = { navController.navigate(CartRoute) }) }
            composable<CartRoute> {
                CartScreen(
                    onBack = { navController.popBackStack() },
                    onOrderCreated = { id -> navController.navigate(OrderRoute(id)) { popUpTo<MenuRoute>() } },
                )
            }
            composable<OrderRoute> { entry ->
                OrderScreen(orderId = entry.toRoute<OrderRoute>().id, onBack = { navController.popBackStack() })
            }
        }
    }
}
