package ru.gusev.tastyandtochka.ordering.infrastructure.persistence

import org.springframework.r2dbc.core.DatabaseClient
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
    override fun append(event: OrderHistoryEvent) =
        db
            .sql("INSERT INTO order_outbox (order_id, payload) VALUES (:orderId, :payload)")
            .bind("orderId", event.orderId)
            .bind("payload", json.writeValueAsString(event))
            .fetch()
            .rowsUpdated()
            .then()

    override fun history(orderId: UUID) =
        db
            .sql("SELECT payload FROM order_history WHERE order_id = :orderId ORDER BY sequence")
            .bind("orderId", orderId)
            .map { row -> decode(row.get("payload", String::class.java)!!) }
            .all()
            .collectList()

    internal fun pending() =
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

    internal fun sent(sequence: Long) =
        db
            .sql("DELETE FROM order_outbox WHERE sequence = :sequence")
            .bind("sequence", sequence)
            .fetch()
            .rowsUpdated()
            .then()

    internal fun record(payload: String) =
        decode(payload).let { event ->
            require(event.version == 1) { "Unsupported order event version: ${event.version}" }
            db
                .sql("INSERT INTO order_history (event_id, order_id, payload) VALUES (:eventId, :orderId, :payload) ON CONFLICT (event_id) DO NOTHING")
                .bind("eventId", event.eventId)
                .bind("orderId", event.orderId)
                .bind("payload", payload)
                .fetch()
                .rowsUpdated()
                .then()
        }

    private fun decode(payload: String): OrderHistoryEvent = json.readValue(payload, OrderHistoryEvent::class.java)
}

internal data class PendingEvent(
    val sequence: Long,
    val orderId: UUID,
    val payload: String,
)
