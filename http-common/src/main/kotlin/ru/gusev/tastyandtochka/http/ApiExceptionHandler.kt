package ru.gusev.tastyandtochka.http

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.support.WebExchangeBindException
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebExchange
import java.util.UUID

open class ApiExceptionHandler {
    private val apiLogger = LoggerFactory.getLogger(ApiExceptionHandler::class.java)

    @ExceptionHandler(Exception::class)
    fun unexpected(
        exception: Exception,
        request: ServerWebExchange,
    ): ResponseEntity<ApiErrorResponse> {
        logFailure(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", request, exception)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiErrorResponse("INTERNAL_ERROR", "Could not process the request"))
    }

    @ExceptionHandler(WebExchangeBindException::class)
    fun invalidFields(
        exception: WebExchangeBindException,
        request: ServerWebExchange,
    ): ResponseEntity<ApiErrorResponse> {
        val messages = ArrayList<String>()
        for (fieldError in exception.bindingResult.fieldErrors) {
            messages.add("${fieldError.field}: ${fieldError.defaultMessage}")
        }
        val message =
            if (messages.isEmpty()) {
                "Request contains missing or invalid fields"
            } else {
                messages.joinToString("; ")
            }
        return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message, request)
    }

    @ExceptionHandler(ResponseStatusException::class)
    fun invalidRequest(
        exception: ResponseStatusException,
        request: ServerWebExchange,
    ): ResponseEntity<ApiErrorResponse> {
        val status = exception.statusCode
        val (code, message) =
            when (status.value()) {
                400 -> "INVALID_REQUEST" to "Request contains missing or invalid fields"
                404 -> "NOT_FOUND" to "Requested resource was not found"
                405 -> "METHOD_NOT_ALLOWED" to "HTTP method is not supported for this resource"
                406 -> "NOT_ACCEPTABLE" to "Requested response format is not supported"
                415 -> "UNSUPPORTED_MEDIA_TYPE" to "Request Content-Type is not supported"
                else ->
                    if (status.is5xxServerError) {
                        "INTERNAL_ERROR" to "Could not process the request"
                    } else {
                        "INVALID_REQUEST" to "Request could not be processed"
                    }
            }
        logFailure(status, code, request, exception)
        return ResponseEntity
            .status(status)
            .headers(exception.headers)
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiErrorResponse(code, message))
    }

    protected fun error(
        status: HttpStatus,
        code: String,
        message: String,
        request: ServerWebExchange,
        productIds: Set<UUID>? = null,
        exception: Exception? = null,
    ): ResponseEntity<ApiErrorResponse> {
        logFailure(status, code, request, exception)
        return ResponseEntity
            .status(status)
            .contentType(MediaType.APPLICATION_JSON)
            .body(ApiErrorResponse(code, message, productIds))
    }

    private fun logFailure(
        status: HttpStatusCode,
        code: String,
        request: ServerWebExchange,
        exception: Exception? = null,
    ) {
        val method = request.request.method.name()
        val path = request.request.path.value()
        when {
            status.is5xxServerError ->
                apiLogger.error(
                    "Request failed requestId={} method={} path={} status={} code={}",
                    request.request.id,
                    method,
                    path,
                    status.value(),
                    code,
                    exception,
                )
            status.value() == 409 ->
                apiLogger.warn(
                    "Request conflicted requestId={} method={} path={} status={} code={}",
                    request.request.id,
                    method,
                    path,
                    status.value(),
                    code,
                )
            else ->
                apiLogger.debug(
                    "Request rejected requestId={} method={} path={} status={} code={}",
                    request.request.id,
                    method,
                    path,
                    status.value(),
                    code,
                )
        }
    }
}

data class ApiErrorResponse(
    val code: String,
    val message: String,
    val productIds: Set<UUID>? = null,
)
