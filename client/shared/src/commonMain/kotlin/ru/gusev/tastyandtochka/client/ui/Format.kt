package ru.gusev.tastyandtochka.client.ui

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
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

/** "2026-12-15T18:35:33.6Z" -> "15.12, 21:35" in the user's own time zone. */
fun formatTime(iso: String): String =
    runCatching {
        val time = kotlin.time.Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
        "${time.day.pad()}.${time.month.number.pad()}, ${time.hour.pad()}:${time.minute.pad()}"
    }.getOrDefault(iso)

private fun Int.pad() = toString().padStart(2, '0')

/** Cancel failure text; a 409 means the kitchen already moved the order on. */
fun ApiException.cancelMessage(): String =
    when {
        code == "ORDER_STATUS_CONFLICT" || code == "INVALID_ORDER_STATUS_TRANSITION" ->
            "Заказ уже нельзя отменить: его статус изменился. Мы обновили данные."
        kind == FailureKind.NETWORK -> "Нет связи с сервером. Заказ не отменён, попробуйте ещё раз."
        kind == FailureKind.TIMEOUT -> "Сервер не подтвердил отмену. Мы обновили данные: проверьте статус заказа."
        else -> "Не удалось отменить заказ. Попробуйте чуть позже."
    }
