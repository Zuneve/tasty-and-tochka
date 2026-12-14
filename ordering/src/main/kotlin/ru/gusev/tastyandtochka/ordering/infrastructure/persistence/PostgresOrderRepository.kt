package ru.gusev.tastyandtochka.ordering.infrastructure.persistence

import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.data.annotation.Id
import org.springframework.data.domain.Sort
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate
import org.springframework.data.relational.core.mapping.Table
import org.springframework.data.relational.core.query.Criteria
import org.springframework.data.relational.core.query.Query
import org.springframework.data.relational.core.query.Update
import org.springframework.stereotype.Repository
import ru.gusev.tastyandtochka.ordering.application.OrderRepository
import ru.gusev.tastyandtochka.ordering.domain.Order
import ru.gusev.tastyandtochka.ordering.domain.OrderItem
import ru.gusev.tastyandtochka.ordering.domain.OrderStatus
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class PostgresOrderRepository(
    private val template: R2dbcEntityTemplate,
) : OrderRepository {
    override suspend fun save(order: Order) {
        val row = OrderRow(order.id, order.status.name, order.totalPriceInKopecks, order.createdAt.atOffset(ZoneOffset.UTC))
        template.insert(row).awaitSingle()

        for (item in order.items) {
            val itemRow = OrderItemRow(order.id, item.productId, item.productName, item.unitPriceInKopecks, item.quantity)
            template.insert(itemRow).awaitSingle()
        }
    }

    override suspend fun findById(id: UUID): Order? {
        val orderQuery = Query.query(Criteria.where("id").`is`(id))
        val row =
            template
                .select(OrderRow::class.java)
                .matching(orderQuery)
                .one()
                .awaitSingleOrNull() ?: return null
        val itemsQuery = Query.query(Criteria.where("orderId").`is`(id)).sort(Sort.by("productId"))
        val itemRows =
            template
                .select(OrderItemRow::class.java)
                .matching(itemsQuery)
                .all()
                .collectList()
                .awaitSingle()
        val items = itemRows.map { itemRow -> OrderItem(itemRow.productId, itemRow.productName, itemRow.unitPriceInKopecks, itemRow.quantity) }
        val order = Order.restore(row.id, items, row.createdAt.toInstant(), OrderStatus.valueOf(row.status))
        check(order.totalPriceInKopecks == row.totalPriceInKopecks) { "Stored order total does not match its items" }
        return order
    }

    override suspend fun updateStatus(
        order: Order,
        expectedStatus: OrderStatus,
    ): Boolean {
        val condition =
            Criteria
                .where("id")
                .`is`(order.id)
                .and("status")
                .`is`(expectedStatus.name)
        val query = Query.query(condition)
        val update = Update.update("status", order.status.name)
        val updatedRows =
            template
                .update(OrderRow::class.java)
                .matching(query)
                .apply(update)
                .awaitSingle()
        return updatedRows == 1L
    }
}

@Table("orders")
private data class OrderRow(
    @Id val id: UUID,
    val status: String,
    val totalPriceInKopecks: Long,
    val createdAt: OffsetDateTime,
)

@Table("order_items")
private data class OrderItemRow(
    val orderId: UUID,
    val productId: UUID,
    val productName: String,
    val unitPriceInKopecks: Long,
    val quantity: Int,
)
