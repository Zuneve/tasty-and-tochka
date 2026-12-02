package ru.gusev.tastyandtochka.ordering.infrastructure.http

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ServerWebExchange
import ru.gusev.tastyandtochka.http.ApiExceptionHandler
import ru.gusev.tastyandtochka.ordering.api.CatalogTimeoutException
import ru.gusev.tastyandtochka.ordering.api.CatalogUnavailableException
import ru.gusev.tastyandtochka.ordering.api.InvalidOrderException
import ru.gusev.tastyandtochka.ordering.api.OrderAmountTooLargeException
import ru.gusev.tastyandtochka.ordering.api.OrderNotFoundException
import ru.gusev.tastyandtochka.ordering.api.OrderStatusConflictException
import ru.gusev.tastyandtochka.ordering.api.ProductsNotFoundException
import ru.gusev.tastyandtochka.ordering.api.ProductsUnavailableException
import ru.gusev.tastyandtochka.ordering.domain.InvalidOrderStatusTransitionException

@RestControllerAdvice
class OrderExceptionHandler : ApiExceptionHandler() {
    @ExceptionHandler(CatalogTimeoutException::class)
    fun catalogTimeout(
        exception: CatalogTimeoutException,
        request: ServerWebExchange,
    ) = error(HttpStatus.GATEWAY_TIMEOUT, "CATALOG_TIMEOUT", "Catalog timed out", request, exception = exception)

    @ExceptionHandler(CatalogUnavailableException::class)
    fun catalogUnavailable(
        exception: CatalogUnavailableException,
        request: ServerWebExchange,
    ) = error(HttpStatus.SERVICE_UNAVAILABLE, "CATALOG_UNAVAILABLE", "Catalog is unavailable", request, exception = exception)

    @ExceptionHandler(InvalidOrderException::class)
    fun invalidOrder(
        exception: InvalidOrderException,
        request: ServerWebExchange,
    ) = error(HttpStatus.BAD_REQUEST, "INVALID_ORDER", exception.message ?: "Invalid order", request)

    @ExceptionHandler(ProductsNotFoundException::class)
    fun missingProducts(
        exception: ProductsNotFoundException,
        request: ServerWebExchange,
    ) = error(HttpStatus.UNPROCESSABLE_CONTENT, "PRODUCTS_NOT_FOUND", "Some requested products do not exist", request, exception.productIds)

    @ExceptionHandler(ProductsUnavailableException::class)
    fun unavailableProducts(
        exception: ProductsUnavailableException,
        request: ServerWebExchange,
    ) = error(HttpStatus.UNPROCESSABLE_CONTENT, "PRODUCTS_UNAVAILABLE", "Some requested products are unavailable", request, exception.productIds)

    @ExceptionHandler(OrderAmountTooLargeException::class)
    fun amountTooLarge(request: ServerWebExchange) = error(HttpStatus.UNPROCESSABLE_CONTENT, "ORDER_AMOUNT_TOO_LARGE", "Order amount exceeds the supported range", request)

    @ExceptionHandler(OrderNotFoundException::class)
    fun missingOrder(
        exception: OrderNotFoundException,
        request: ServerWebExchange,
    ) = error(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", exception.message ?: "Order was not found", request)

    @ExceptionHandler(OrderStatusConflictException::class)
    fun statusConflict(
        exception: OrderStatusConflictException,
        request: ServerWebExchange,
    ) = error(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT", exception.message ?: "Order status has changed", request)

    @ExceptionHandler(InvalidOrderStatusTransitionException::class)
    fun invalidTransition(
        exception: InvalidOrderStatusTransitionException,
        request: ServerWebExchange,
    ) = error(HttpStatus.CONFLICT, "INVALID_ORDER_STATUS_TRANSITION", exception.message ?: "Order status transition is not allowed", request)
}
