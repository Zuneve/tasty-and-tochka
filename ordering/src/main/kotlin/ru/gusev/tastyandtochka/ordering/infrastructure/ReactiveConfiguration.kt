package ru.gusev.tastyandtochka.ordering.infrastructure

import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.transaction.ReactiveTransactionManager
import org.springframework.transaction.reactive.TransactionalEventPublisher
import org.springframework.transaction.reactive.TransactionalOperator

@Configuration
class ReactiveConfiguration {
    @Bean
    fun transactionalOperator(manager: ReactiveTransactionManager): TransactionalOperator = TransactionalOperator.create(manager)

    @Bean
    fun transactionalEventPublisher(publisher: ApplicationEventPublisher): TransactionalEventPublisher {
        return TransactionalEventPublisher(publisher)
    }
}
