package ru.gusev.tastyandtochka.client.data

enum class FailureKind {
    /** No connection or the server is unreachable. */
    NETWORK,

    /** The server did not answer in time. */
    TIMEOUT,

    /** The server failed or returned something unexpected (5xx, bad body). */
    SERVER,

    /** The server rejected the request (4xx); the user can fix the data. */
    REJECTED,
}

class ApiException(
    val kind: FailureKind,
    val status: Int? = null,
    val code: String? = null,
    val productIds: List<String> = emptyList(),
    cause: Throwable? = null,
) : Exception("$kind status=$status code=$code", cause)
