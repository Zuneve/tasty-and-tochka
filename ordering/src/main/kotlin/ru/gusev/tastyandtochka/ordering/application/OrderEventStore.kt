package ru.gusev.tastyandtochka.ordering.application

import ru.gusev.tastyandtochka.ordering.domain.OrderStatus
import java.time.Instant
import java.util.UUID

interface OrderEventStore {
    suspend fun append(event: OrderHistoryEvent)

    suspend fun history(orderId: UUID): List<OrderHistoryEvent>
}

data class OrderHistoryEvent(
    val orderId: UUID,
    val previousStatus: OrderStatus?,
    val status: OrderStatus,
    val eventId: UUID = UUID.randomUUID(),
    val occurredAt: Instant = Instant.now(),
    val version: Int = 1,
)
