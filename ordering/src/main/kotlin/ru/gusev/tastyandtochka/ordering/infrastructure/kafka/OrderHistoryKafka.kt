package ru.gusev.tastyandtochka.ordering.infrastructure.kafka

import jakarta.annotation.PreDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.SmartLifecycle
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.util.backoff.FixedBackOff
import ru.gusev.tastyandtochka.ordering.infrastructure.persistence.PostgresOrderEventStore
import tools.jackson.core.JacksonException

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = ["app.kafka.enabled"], havingValue = "true", matchIfMissing = true)
class OrderHistoryKafka(
    private val store: PostgresOrderEventStore,
    private val kafka: KafkaTemplate<String, String>,
    @Value("\${app.kafka.topic}") private val topic: String,
) : SmartLifecycle {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Volatile
    private var running = false
    private var relay: Job? = null

    override fun getPhase() = 0

    override fun isRunning() = running

    override fun start() {
        running = true
        // Kafka send may block briefly while it waits for broker metadata.
        relay =
            CoroutineScope(Dispatchers.IO).launch {
                while (running) {
                    try {
                        for (event in withTimeout(3000) { store.pending().awaitSingle() }) {
                            if (!running) break
                            kafka.send(topic, event.orderId.toString(), event.payload).await()
                            withTimeout(3000) { store.sent(event.sequence).awaitSingleOrNull() }
                        }
                        delay(250)
                    } catch (failure: Exception) {
                        currentCoroutineContext().ensureActive()
                        logger.warn("Outbox delivery failed; will retry", failure)
                        delay(1000)
                    }
                }
            }
    }

    override fun stop(callback: Runnable) {
        stop()
        relay?.invokeOnCompletion { callback.run() } ?: callback.run()
    }

    override fun stop() {
        running = false
    }

    @PreDestroy
    fun cancelRelay() {
        relay?.cancel()
    }

    @KafkaListener(topics = ["\${app.kafka.topic}"])
    fun project(payload: String) {
        // The listener has its own thread; acknowledge only after the DB write commits.
        runBlocking { withTimeout(3000) { store.record(payload).awaitSingleOrNull() } }
    }

    // Retry temporary failures (e.g. the DB is down) until they pass, so no history is lost.
    // A message that can never be recorded is logged and skipped instead of blocking the partition.
    @Bean
    fun historyErrorHandler() =
        DefaultErrorHandler(FixedBackOff(1000, FixedBackOff.UNLIMITED_ATTEMPTS)).apply {
            addNotRetryableExceptions(
                JacksonException::class.java, // not valid event JSON
                IllegalArgumentException::class.java, // unsupported event version
                DataIntegrityViolationException::class.java, // event for an unknown order
            )
        }
}
