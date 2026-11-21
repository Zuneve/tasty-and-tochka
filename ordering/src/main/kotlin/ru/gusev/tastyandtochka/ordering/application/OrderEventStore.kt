package ru.gusev.tastyandtochka.ordering.application

import reactor.core.publisher.Mono
import ru.gusev.tastyandtochka.ordering.domain.OrderStatus
import java.time.Instant
import java.util.UUID

interface OrderEventStore {
    fun append(event: OrderHistoryEvent): Mono<Void>

    fun history(orderId: UUID): Mono<List<OrderHistoryEvent>>
}

data class OrderHistoryEvent(
    val orderId: UUID,
    val previousStatus: OrderStatus?,
    val status: OrderStatus,
    val eventId: UUID = UUID.randomUUID(),
    val occurredAt: Instant = Instant.now(),
    val version: Int = 1,
)
