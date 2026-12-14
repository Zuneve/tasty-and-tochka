package ru.gusev.tastyandtochka.ordering.application

import ru.gusev.tastyandtochka.ordering.domain.Order
import ru.gusev.tastyandtochka.ordering.domain.OrderStatus
import java.util.UUID

interface OrderRepository {
    suspend fun save(order: Order)

    suspend fun findById(id: UUID): Order?

    suspend fun updateStatus(
        order: Order,
        expectedStatus: OrderStatus,
    ): Boolean
}
