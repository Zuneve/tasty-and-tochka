package ru.gusev.tastyandtochka.client.data

/** Backend address; differs per platform (the Android emulator reaches the host as 10.0.2.2). */
expect fun defaultBaseUrl(): String
