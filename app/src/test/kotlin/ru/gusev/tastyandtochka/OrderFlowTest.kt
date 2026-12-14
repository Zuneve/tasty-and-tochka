package ru.gusev.tastyandtochka

import io.grpc.Server
import io.grpc.ServerBuilder
import io.grpc.Status
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationListener
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.event.ContextClosedEvent
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.core.KafkaTemplate
import org.testcontainers.DockerClientFactory
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import ru.gusev.tastyandtochka.contracts.catalog.v1.CatalogGrpcKt
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsRequest
import ru.gusev.tastyandtochka.contracts.catalog.v1.GetProductsResponse
import ru.gusev.tastyandtochka.contracts.catalog.v1.ProductSnapshot
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Testcontainers
class OrderFlowTest {
    companion object {
        private const val AVAILABLE = "20000000-0000-0000-0000-000000000001"
        private const val UNAVAILABLE = "20000000-0000-0000-0000-000000000006"

        @Container
        @JvmField
        val catalogDb = PostgreSQLContainer("postgres:17")

        @Container
        @JvmField
        val orderingDb = PostgreSQLContainer("postgres:17")

        @Container
        @JvmField
        val kafka = KafkaContainer("apache/kafka:4.1.1")
    }

    private val client = HttpClient.newHttpClient()
    private val json = JsonMapper()
    private val jdbc get() = JdbcTemplate(testDataSource(orderingDb))

    @Test
    fun `orders across services and rebuilds history after Kafka is unavailable`() {
        startCatalog(catalogDb).use { catalog ->
            startOrdering(
                orderingDb,
                catalog.getBean(Server::class.java).port,
                "--spring.kafka.bootstrap-servers=${kafka.bootstrapServers}",
                kafkaEnabled = true,
            ).use { ordering ->
                // Messages that can never be recorded must be skipped, not block the events after them.
                val kafkaTemplate = ordering.getBean(KafkaTemplate::class.java) as KafkaTemplate<String, String>
                for (broken in listOf(
                    "not json",
                    historyEvent(UUID.randomUUID(), version = 2),
                    historyEvent(UUID.randomUUID(), version = 1),
                )) {
                    kafkaTemplate.send("order-history.v1", broken).get()
                }

                val product = read(send(catalog, "GET", "/api/v1/products"), 200).single { it["id"].asString() == AVAILABLE }
                val created = send(ordering, "POST", "/api/v1/orders", orderBody(AVAILABLE))
                val order = read(created, 201)
                val path = created.headers().firstValue("Location").orElseThrow()
                assertEquals(product["priceInKopecks"].asLong() * 2, order["totalPriceInKopecks"].asLong())
                assertEquals(product["name"].asString(), order["items"][0]["productName"].asString())
                assertEquals("CREATED", order["status"].asString())
                eventually { history(ordering, path) == listOf("CREATED") && count("order_outbox") == 0 }

                val ordersBefore = count("orders")
                assertEquals("PRODUCTS_UNAVAILABLE", read(send(ordering, "POST", "/api/v1/orders", orderBody(UNAVAILABLE)), 422)["code"].asString())
                assertEquals(ordersBefore, count("orders"))
                assertEquals(0, count("order_outbox"))

                val docker = DockerClientFactory.instance().client()
                docker.pauseContainerCmd(kafka.containerId).exec()
                try {
                    // Replay an already projected event, as if a relay crashed after Kafka acknowledged it.
                    jdbc.update(
                        "INSERT INTO order_outbox (order_id, payload) SELECT order_id, payload FROM order_history WHERE order_id = ?",
                        UUID.fromString(order["id"].asString()),
                    )
                    val preparing = send(ordering, "PATCH", "$path/status", """{"status":"PREPARING","expectedStatus":"CREATED"}""")
                    assertEquals("PREPARING", read(preparing, 200)["status"].asString())
                    assertEquals(2, count("order_outbox"))
                    assertEquals(listOf("CREATED"), history(ordering, path))
                } finally {
                    docker.unpauseContainerCmd(kafka.containerId).exec()
                }
                eventually { history(ordering, path) == listOf("CREATED", "PREPARING") && count("order_outbox") == 0 }

                catalog.close()
                assertEquals("CATALOG_UNAVAILABLE", read(send(ordering, "POST", "/api/v1/orders", orderBody(AVAILABLE)), 503)["code"].asString())
                assertEquals("PREPARING", read(send(ordering, "GET", path), 200)["status"].asString())
                assertEquals(ordersBefore, count("orders"))
                assertEquals(0, count("order_outbox"))
            }
        }
    }

    @Test
    fun `finds missing products when a legacy catalog omits missing product IDs`() {
        val legacyCatalog = grpc { GetProductsResponse.getDefaultInstance() }
        try {
            startOrdering(orderingDb, legacyCatalog.port).use { ordering ->
                val ordersBefore = count("orders")

                val error = read(send(ordering, "POST", "/api/v1/orders", orderBody(AVAILABLE)), 422)

                assertEquals("PRODUCTS_NOT_FOUND", error["code"].asString())
                assertEquals(AVAILABLE, error["productIds"].single().asString())
                assertEquals(ordersBefore, count("orders"))
            }
        } finally {
            legacyCatalog.shutdownNow()
        }
    }

    @Test
    fun `catalog deadline aborts checkout without retrying or writing the order`() {
        val calls = AtomicInteger()
        val fake =
            grpc {
                calls.incrementAndGet()
                delay(5000)
                GetProductsResponse.getDefaultInstance()
            }
        try {
            startOrdering(orderingDb, fake.port, "--catalog.grpc.deadline-ms=1000", "--catalog.grpc.budget-ms=2000").use { ordering ->
                val ordersBefore = count("orders")
                val outboxBefore = count("order_outbox")
                val response = send(ordering, "POST", "/api/v1/orders", orderBody(AVAILABLE))
                assertEquals("CATALOG_TIMEOUT", read(response, 504)["code"].asString())
                assertEquals(1, calls.get())
                assertEquals(ordersBefore, count("orders"))
                assertEquals(outboxBefore, count("order_outbox"))
            }
        } finally {
            fake.shutdownNow()
        }
    }

    @Test
    fun `ordering shutdown lets a checkout commit after retrying a temporary catalog failure`() {
        val enteredCatalog = CountDownLatch(1)
        val reply = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val fake =
            grpc {
                if (calls.incrementAndGet() == 1) throw Status.UNAVAILABLE.asException()
                enteredCatalog.countDown()
                reply.await()
                val item =
                    ProductSnapshot
                        .newBuilder()
                        .setId(AVAILABLE)
                        .setName("Burger")
                        .setPriceInKopecks(100)
                        .setAvailable(true)
                GetProductsResponse.newBuilder().addProducts(item).build()
            }
        try {
            startOrdering(orderingDb, fake.port, "--catalog.grpc.deadline-ms=5000", "--catalog.grpc.budget-ms=5500").use { ordering ->
                val outboxBefore = count("order_outbox")
                val closing = CountDownLatch(1)
                ordering.addApplicationListener(ApplicationListener<ContextClosedEvent> { closing.countDown() })
                val result = client.sendAsync(request(ordering, "POST", "/api/v1/orders", orderBody(AVAILABLE)), HttpResponse.BodyHandlers.ofString())
                assertTrue(enteredCatalog.await(3, TimeUnit.SECONDS))
                val shutdown = CompletableFuture.runAsync(ordering::close)
                try {
                    assertTrue(closing.await(2, TimeUnit.SECONDS))
                } finally {
                    reply.complete(Unit)
                }
                read(result.get(5, TimeUnit.SECONDS), 201)
                shutdown.get(10, TimeUnit.SECONDS)
                assertEquals(2, calls.get())
                assertEquals(outboxBefore + 1, count("order_outbox"))
            }
        } finally {
            reply.complete(Unit)
            fake.shutdownNow()
        }
    }

    private fun grpc(reply: suspend () -> GetProductsResponse): Server =
        ServerBuilder
            .forPort(0)
            .addService(
                object : CatalogGrpcKt.CatalogCoroutineImplBase() {
                    override suspend fun getProductsForOrder(request: GetProductsRequest): GetProductsResponse = reply()
                },
            ).build()
            .start()

    private fun history(
        context: ConfigurableApplicationContext,
        path: String,
    ): List<String> = read(send(context, "GET", "$path/history"), 200).toList().map { it["status"].asString() }

    private fun send(
        context: ConfigurableApplicationContext,
        method: String,
        path: String,
        payload: String? = null,
    ) = client.send(request(context, method, path, payload), HttpResponse.BodyHandlers.ofString())

    private fun request(
        context: ConfigurableApplicationContext,
        method: String,
        path: String,
        payload: String?,
    ) = HttpRequest
        .newBuilder(URI.create("http://localhost:${context.environment.getRequiredProperty("local.server.port")}$path"))
        .timeout(Duration.ofSeconds(10))
        .header("Content-Type", "application/json")
        .method(method, payload?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
        .build()

    private fun read(
        response: HttpResponse<String>,
        status: Int,
    ): JsonNode {
        assertEquals(status, response.statusCode(), response.body())
        return json.readTree(response.body())
    }

    private fun count(table: String) = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!

    private fun orderBody(product: String) = """{"items":[{"productId":"$product","quantity":2}]}"""

    private fun historyEvent(
        orderId: UUID,
        version: Int,
    ) = """{"orderId":"$orderId","status":"CREATED","eventId":"${UUID.randomUUID()}","occurredAt":"2026-01-01T00:00:00Z","version":$version}"""

    private fun eventually(
        timeout: Duration = Duration.ofSeconds(30),
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + timeout.toNanos()
        while (System.nanoTime() < deadline) {
            if (condition()) return
            Thread.sleep(50)
        }
        assertTrue(condition(), "Condition did not become true within $timeout")
    }
}
