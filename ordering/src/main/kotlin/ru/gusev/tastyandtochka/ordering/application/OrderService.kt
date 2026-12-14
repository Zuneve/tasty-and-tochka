package ru.gusev.tastyandtochka.ordering.application

import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.reactive.TransactionalEventPublisher
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.reactive.executeAndAwait
import ru.gusev.tastyandtochka.ordering.api.InvalidOrderException
import ru.gusev.tastyandtochka.ordering.api.OrderAmountTooLargeException
import ru.gusev.tastyandtochka.ordering.api.OrderNotFoundException
import ru.gusev.tastyandtochka.ordering.api.OrderStatusConflictException
import ru.gusev.tastyandtochka.ordering.api.ProductsNotFoundException
import ru.gusev.tastyandtochka.ordering.api.ProductsUnavailableException
import ru.gusev.tastyandtochka.ordering.domain.Order
import ru.gusev.tastyandtochka.ordering.domain.OrderItem
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class OrderService(
    private val catalog: OrderCatalog,
    private val repository: OrderRepository,
    private val events: TransactionalEventPublisher,
    private val eventStore: OrderEventStore,
    private val transactions: TransactionalOperator,
) {
    suspend fun create(command: CreateOrderCommand): Order {
        val productIds = validateItems(command.items)
        val order = buildOrder(command.items, checkProducts(productIds, catalog.findProducts(productIds)))
        return transactions.executeAndAwait {
            repository.save(order)
            eventStore.append(OrderHistoryEvent(order.id, null, order.status))
            events.publishEvent(OrderCreatedEvent(order.id, order.items.size, order.totalPriceInKopecks)).awaitSingleOrNull()
            order
        }
    }

    @Transactional(readOnly = true)
    suspend fun get(id: UUID): Order = repository.findById(id) ?: throw OrderNotFoundException(id)

    suspend fun changeStatus(
        id: UUID,
        command: ChangeOrderStatusCommand,
    ): Order =
        transactions.executeAndAwait {
            val order = get(id)
            if (order.status != command.expectedStatus) {
                throw OrderStatusConflictException(id)
            }
            val previousStatus = order.status
            order.changeStatus(command.status)
            if (!repository.updateStatus(order, command.expectedStatus)) {
                throw OrderStatusConflictException(id)
            }
            eventStore.append(OrderHistoryEvent(id, previousStatus, order.status))
            events.publishEvent(OrderStatusChangedEvent(id, previousStatus, order.status)).awaitSingleOrNull()
            order
        }

    suspend fun history(id: UUID): List<OrderHistoryEvent> {
        get(id)
        return eventStore.history(id)
    }

    private fun validateItems(items: List<RequestedOrderItem>): Set<UUID> {
        if (items.isEmpty() || items.size > 100) {
            throw InvalidOrderException("Order must contain between 1 and 100 items")
        }

        val productIds = HashSet<UUID>()
        for (item in items) {
            if (item.quantity < 1 || item.quantity > 99) {
                throw InvalidOrderException("Quantity must be between 1 and 99")
            }
            if (!productIds.add(item.productId)) {
                throw InvalidOrderException("Order must not contain duplicate products")
            }
        }
        return productIds
    }

    private fun checkProducts(
        ids: Set<UUID>,
        products: List<ProductForOrder>,
    ): Map<UUID, ProductForOrder> {
        val productsById = HashMap<UUID, ProductForOrder>()
        for (product in products) {
            productsById[product.id] = product
        }

        val missingIds = HashSet<UUID>()
        val unavailableIds = HashSet<UUID>()
        for (id in ids) {
            val product = productsById[id]
            if (product == null) {
                missingIds.add(id)
            } else if (!product.available) {
                unavailableIds.add(id)
            }
        }
        if (missingIds.isNotEmpty()) {
            throw ProductsNotFoundException(missingIds)
        }
        if (unavailableIds.isNotEmpty()) {
            throw ProductsUnavailableException(unavailableIds)
        }
        return productsById
    }

    private fun buildOrder(
        requestedItems: List<RequestedOrderItem>,
        products: Map<UUID, ProductForOrder>,
    ): Order {
        try {
            // Return positions in the same stable order as when reading the order from PostgreSQL.
            val sortedItems = requestedItems.sortedBy { requestedItem -> requestedItem.productId.toString() }
            val items = ArrayList<OrderItem>(sortedItems.size)
            for (requestedItem in sortedItems) {
                val product = products.getValue(requestedItem.productId)
                items.add(OrderItem(product.id, product.name, product.priceInKopecks, requestedItem.quantity))
            }
            return Order(UUID.randomUUID(), items, Instant.now().truncatedTo(ChronoUnit.MICROS))
        } catch (_: ArithmeticException) {
            throw OrderAmountTooLargeException()
        }
    }
}
