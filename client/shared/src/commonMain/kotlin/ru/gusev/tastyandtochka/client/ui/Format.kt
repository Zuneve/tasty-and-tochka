package ru.gusev.tastyandtochka.client.ui

import ru.gusev.tastyandtochka.client.data.ApiException
import ru.gusev.tastyandtochka.client.data.FailureKind

/** 9900 -> "99 ₽", 9950 -> "99,50 ₽". The server always speaks kopecks. */
fun formatPrice(kopecks: Long): String {
    val rubles = kopecks / 100
    val rest = kopecks % 100
    return if (rest == 0L) "$rubles ₽" else "$rubles,${rest.toString().padStart(2, '0')} ₽"
}

/** What went wrong, in words the user can act on. */
fun ApiException.userMessage(): String =
    when (kind) {
        FailureKind.NETWORK -> "Нет связи с сервером. Проверьте подключение к сети."
        FailureKind.TIMEOUT -> "Сервер долго не отвечает."
        FailureKind.SERVER -> "Сервер временно недоступен. Попробуйте чуть позже."
        FailureKind.REJECTED -> "Сервер не принял запрос."
    }

fun statusLabel(status: String): String =
    when (status) {
        "CREATED" -> "Принят"
        "PREPARING" -> "Готовится"
        "READY" -> "Готов к выдаче"
        "COMPLETED" -> "Выдан"
        "CANCELLED" -> "Отменён"
        else -> status
    }

fun shortOrderNumber(id: String): String = id.take(8).uppercase()

/**
 * Message for a failed "place order" request. A server answer (503, 422...) means the order was not created;
 * only a timeout leaves the outcome unknown, so that case says so and never retries by itself.
 */
fun ApiException.orderMessage(productNames: Map<String, String>): String {
    val names = productIds.mapNotNull { productNames[it] }.joinToString(", ")
    return when {
        code == "PRODUCTS_UNAVAILABLE" -> "Сейчас нет в наличии: ${names.ifEmpty { "часть товаров" }}."
        code == "PRODUCTS_NOT_FOUND" -> "Этих позиций уже нет в меню: ${names.ifEmpty { "часть товаров" }}."
        kind == FailureKind.REJECTED -> "Заказ не принят. Проверьте состав корзины."
        kind == FailureKind.NETWORK -> "Нет связи с сервером. Заказ не отправлен, корзина сохранена."
        kind == FailureKind.TIMEOUT ->
            "Сервер не ответил вовремя. Заказ мог оформиться, поэтому мы не отправляем его повторно сами. " +
                "Если оформить ещё раз, возможен дубль."
        else -> "Сервис заказов временно недоступен. Заказ не создан, корзина сохранена."
    }
}
