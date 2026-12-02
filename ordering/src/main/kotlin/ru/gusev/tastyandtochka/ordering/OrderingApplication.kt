package ru.gusev.tastyandtochka.ordering

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.PropertySource

@SpringBootApplication
@PropertySource("classpath:ordering.properties")
class OrderingApplication

fun main(args: Array<String>) {
    runApplication<OrderingApplication>(*args)
}
