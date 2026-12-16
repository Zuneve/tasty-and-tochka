package ru.gusev.tastyandtochka.client

import ru.gusev.tastyandtochka.client.data.Cart
import ru.gusev.tastyandtochka.client.data.OrderIdStore
import ru.gusev.tastyandtochka.client.data.TastyApi

/** Single place that wires dependencies; swapped for fakes in tests. */
object AppContainer {
    val api: TastyApi by lazy { TastyApi() }
    val cart: Cart by lazy { Cart() }
    val orderIds: OrderIdStore by lazy { OrderIdStore() }
}
