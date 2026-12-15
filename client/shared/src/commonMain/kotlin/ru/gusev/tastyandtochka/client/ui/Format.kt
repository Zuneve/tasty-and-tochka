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
