package ru.gusev.tastyandtochka.client

import ru.gusev.tastyandtochka.client.data.TastyApi

/** Single place that wires dependencies; swapped for a test API in tests. */
object AppContainer {
    val api: TastyApi by lazy { TastyApi() }
}
