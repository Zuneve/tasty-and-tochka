package ru.gusev.tastyandtochka.client.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

fun defaultHttpClient(): HttpClient =
    HttpClient {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 15_000
        }
        expectSuccess = false
    }

@Serializable
private class ErrorBody(
    val code: String? = null,
    val productIds: List<String>? = null,
)

/** The only place that knows about URLs and HTTP; everything above works with models and [ApiException]. */
class TastyApi(
    private val baseUrl: String = defaultBaseUrl(),
    private val http: HttpClient = defaultHttpClient(),
) {
    suspend fun categories(): List<Category> = get("categories")

    suspend fun products(): List<Product> = get("products")

    suspend fun order(id: String): Order = get("orders/$id")

    suspend fun history(id: String): List<HistoryEvent> = get("orders/$id/history")

    /** Cancels only a freshly created order; the server rejects it with 409 if the status has already moved on. */
    suspend fun cancelOrder(id: String): Order =
        request {
            http.patch("$baseUrl/orders/$id/status") {
                contentType(ContentType.Application.Json)
                setBody(ChangeStatusRequest(status = "CANCELLED", expectedStatus = "CREATED"))
            }
        }.decode()

    /** Never retried automatically: after a timeout we cannot know whether the server created the order. */
    suspend fun createOrder(items: List<RequestedItem>): Order =
        request {
            http.post("$baseUrl/orders") {
                contentType(ContentType.Application.Json)
                setBody(CreateOrderRequest(items))
            }
        }.decode()

    private suspend inline fun <reified T> get(path: String): T = request { http.get("$baseUrl/$path") }.decode()

    private suspend inline fun <reified T> HttpResponse.decode(): T =
        try {
            body()
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            throw ApiException(FailureKind.SERVER, status.value, cause = failure)
        }

    private suspend fun request(send: suspend () -> HttpResponse): HttpResponse {
        val response =
            try {
                send()
            } catch (failure: HttpRequestTimeoutException) {
                throw ApiException(FailureKind.TIMEOUT, cause = failure)
            } catch (failure: SocketTimeoutException) {
                throw ApiException(FailureKind.TIMEOUT, cause = failure)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                throw ApiException(FailureKind.NETWORK, cause = failure)
            }
        if (response.status.isSuccess()) return response
        val body = runCatching { response.body<ErrorBody>() }.getOrNull()
        val kind = if (response.status.value in 400..499 && response.status.value != 408) FailureKind.REJECTED else FailureKind.SERVER
        throw ApiException(kind, response.status.value, body?.code, body?.productIds.orEmpty())
    }
}
