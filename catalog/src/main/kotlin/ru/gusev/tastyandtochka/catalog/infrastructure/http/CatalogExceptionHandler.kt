package ru.gusev.tastyandtochka.catalog.infrastructure.http

import org.springframework.web.bind.annotation.RestControllerAdvice
import ru.gusev.tastyandtochka.http.ApiExceptionHandler

@RestControllerAdvice
class CatalogExceptionHandler : ApiExceptionHandler()
