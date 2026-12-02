package ru.gusev.tastyandtochka.ordering.application

import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.reactive.TransactionalEventPublisher
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.reactive.executeAndAwait
import reactor.core.publisher.Mono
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
            repository
                .save(order)
                .then(eventStore.append(OrderHistoryEvent(order.id, null, order.status)))
                .then(events.publishEvent(OrderCreatedEvent(order.id, order.items.size, order.totalPriceInKopecks)))
                .awaitSingleOrNull()
            order
        }
    }

    @Transactional(readOnly = true)
    fun get(id: UUID): Mono<Order> = repository.findById(id).switchIfEmpty(Mono.error(OrderNotFoundException(id)))

    @Transactional
    fun changeStatus(
        id: UUID,
        command: ChangeOrderStatusCommand,
    ): Mono<Order> =
        repository
            .findById(id)
            .switchIfEmpty(Mono.error(OrderNotFoundException(id)))
            .flatMap { order ->
                if (order.status != command.expectedStatus) {
                    throw OrderStatusConflictException(id)
                }
                val previousStatus = order.status
                order.changeStatus(command.status)
                repository.updateStatus(order, command.expectedStatus).flatMap { updated ->
                    if (!updated) {
                        throw OrderStatusConflictException(id)
                    }
                    val event = OrderStatusChangedEvent(order.id, previousStatus, order.status)
                    eventStore
                        .append(OrderHistoryEvent(id, previousStatus, order.status))
                        .then(events.publishEvent(event))
                        .thenReturn(order)
                }
            }

    fun history(id: UUID): Mono<List<OrderHistoryEvent>> = get(id).then(eventStore.history(id))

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
