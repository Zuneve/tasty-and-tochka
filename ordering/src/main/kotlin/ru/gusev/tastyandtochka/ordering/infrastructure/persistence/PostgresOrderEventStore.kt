package ru.gusev.tastyandtochka.ordering.infrastructure.persistence

import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.stereotype.Repository
import ru.gusev.tastyandtochka.ordering.application.OrderEventStore
import ru.gusev.tastyandtochka.ordering.application.OrderHistoryEvent
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Repository
class PostgresOrderEventStore(
    private val db: DatabaseClient,
    private val json: JsonMapper,
) : OrderEventStore {
    override suspend fun append(event: OrderHistoryEvent) {
        db
            .sql("INSERT INTO order_outbox (order_id, payload) VALUES (:orderId, :payload)")
            .bind("orderId", event.orderId)
            .bind("payload", json.writeValueAsString(event))
            .fetch()
            .awaitRowsUpdated()
    }

    override suspend fun history(orderId: UUID): List<OrderHistoryEvent> {
        val payloads =
            db
                .sql("SELECT payload FROM order_history WHERE order_id = :orderId ORDER BY sequence")
                .bind("orderId", orderId)
                .mapValue(String::class.java)
                .all()
                .collectList()
                .awaitSingle()
        return payloads.map { payload -> decode(payload) }
    }

    internal suspend fun pending(): List<PendingEvent> =
        db
            .sql("SELECT sequence, order_id, payload FROM order_outbox ORDER BY sequence LIMIT 20")
            .map { row ->
                PendingEvent(
                    row.get("sequence", Long::class.javaObjectType)!!,
                    row.get("order_id", UUID::class.java)!!,
                    row.get("payload", String::class.java)!!,
                )
            }.all()
            .collectList()
            .awaitSingle()

    internal suspend fun sent(sequence: Long) {
        db
            .sql("DELETE FROM order_outbox WHERE sequence = :sequence")
            .bind("sequence", sequence)
            .fetch()
            .awaitRowsUpdated()
    }

    internal suspend fun record(payload: String) {
        val event = decode(payload)
        require(event.version == 1) { "Unsupported order event version: ${event.version}" }
        db
            .sql("INSERT INTO order_history (event_id, order_id, payload) VALUES (:eventId, :orderId, :payload) ON CONFLICT (event_id) DO NOTHING")
            .bind("eventId", event.eventId)
            .bind("orderId", event.orderId)
            .bind("payload", payload)
            .fetch()
            .awaitRowsUpdated()
    }

    private fun decode(payload: String): OrderHistoryEvent = json.readValue(payload, OrderHistoryEvent::class.java)
}

internal data class PendingEvent(
    val sequence: Long,
    val orderId: UUID,
    val payload: String,
)
