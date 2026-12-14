package ru.gusev.tastyandtochka

import io.r2dbc.spi.ConnectionFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.ReactiveTransactionManager
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager
import java.util.UUID
import javax.sql.DataSource

@Testcontainers
class TastyAndTochkaApplicationTests {
    companion object {
        @Container
        @JvmField
        val postgres = PostgreSQLContainer("postgres:17")
    }

    @Test
    fun `upgrades an existing database and preserves data on application restart`() {
        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT count(*) FROM pg_tables WHERE schemaname = 'public'").use { rows ->
                    rows.next()
                    assertEquals(0, rows.getInt(1))
                }
            }
        }

        val firstChangeLog =
            startApplication("classpath:db/changelog/db.changelog-before-status-lock.yaml").use {
                val jdbc = JdbcTemplate(testDataSource(postgres))
                assertMenu(jdbc, expectedChangeSets = 3)
                assertEquals(0, count(jdbc, "orders"))
                assertEquals(0, count(jdbc, "order_items"))
                verifyConstraintsAndStatus(jdbc)
                assertEquals(0L, jdbc.queryForObject("SELECT version FROM orders", Long::class.java))
                changeLog(jdbc)
            }

        val upgradedChangeLog =
            startApplication().use { context ->
                assertEquals(1, context.getBeansOfType(ConnectionFactory::class.java).size)
                assertEquals(1, context.getBeansOfType(ReactiveTransactionManager::class.java).size)
                assertTrue(context.getBeansOfType(DataSource::class.java).isEmpty())
                val jdbc = JdbcTemplate(testDataSource(postgres))
                assertMenu(jdbc)
                assertEquals(firstChangeLog, changeLog(jdbc).take(firstChangeLog.size))
                assertEquals(1, count(jdbc, "orders"))
                assertEquals(1, count(jdbc, "order_items"))
                assertEquals("PREPARING", jdbc.queryForObject("SELECT status FROM orders", String::class.java))
                assertEquals(19900L, jdbc.queryForObject("SELECT total_price_in_kopecks FROM orders", Long::class.java))
                assertEquals(
                    0,
                    jdbc.queryForObject(
                        "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'orders' AND column_name = 'version'",
                        Int::class.java,
                    ),
                )
                changeLog(jdbc)
            }

        startApplication().use {
            val jdbc = JdbcTemplate(testDataSource(postgres))
            assertEquals(upgradedChangeLog, changeLog(jdbc))
            assertEquals(1, count(jdbc, "orders"))
            assertEquals(1, count(jdbc, "order_items"))
            assertEquals("PREPARING", jdbc.queryForObject("SELECT status FROM orders", String::class.java))
        }
    }

    private fun startApplication(
        changeLog: String = "classpath:db/changelog/ordering/master.yaml",
    ): ConfigurableApplicationContext = startOrdering(postgres, 9090, "--spring.liquibase.change-log=$changeLog")

    private fun assertMenu(
        jdbc: JdbcTemplate,
        expectedChangeSets: Int = 7,
    ) {
        assertEquals(3, count(jdbc, "categories"))
        assertEquals(6, count(jdbc, "products"))
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM products WHERE NOT available", Int::class.java))
        assertEquals(expectedChangeSets, count(jdbc, "databasechangelog"))
    }

    private fun verifyConstraintsAndStatus(jdbc: JdbcTemplate) {
        val orderId = UUID.fromString("30000000-0000-0000-0000-000000000001")
        val productId = UUID.fromString("20000000-0000-0000-0000-000000000002")
        jdbc.update("INSERT INTO orders (id, total_price_in_kopecks) VALUES (?, 19900)", orderId)
        insertOrderItem(jdbc, orderId, productId)
        assertEquals("CREATED", jdbc.queryForObject("SELECT status FROM orders", String::class.java))

        // A stale status must not overwrite an order that another request has changed.
        val update = "UPDATE orders SET status = ? WHERE id = ? AND status = 'CREATED'"
        assertEquals(1, jdbc.update(update, "PREPARING", orderId))
        assertEquals(0, jdbc.update(update, "CANCELLED", orderId))
        assertEquals("PREPARING", jdbc.queryForObject("SELECT status FROM orders", String::class.java))

        val missingId = UUID(0L, 0L)
        assertRejected(jdbc, "UPDATE categories SET name = ?", " \t\n")
        assertRejected(jdbc, "UPDATE products SET name = '' WHERE id = ?", productId)
        assertRejected(jdbc, "UPDATE products SET price_in_kopecks = -1 WHERE id = ?", productId)
        assertRejected(jdbc, "UPDATE products SET category_id = ? WHERE id = ?", missingId, productId)

        assertRejected(jdbc, "UPDATE orders SET status = 'UNKNOWN' WHERE id = ?", orderId)
        assertRejected(jdbc, "UPDATE orders SET total_price_in_kopecks = -1 WHERE id = ?", orderId)
        assertRejected(jdbc, "UPDATE order_items SET quantity = 0 WHERE order_id = ?", orderId)
        assertRejected(jdbc, "UPDATE order_items SET quantity = 100 WHERE order_id = ?", orderId)
        assertRejected(jdbc, "UPDATE order_items SET unit_price_in_kopecks = -1 WHERE order_id = ?", orderId)
        assertRejected(jdbc, "UPDATE order_items SET product_name = ' ' WHERE order_id = ?", orderId)
        assertRejected(jdbc, "UPDATE order_items SET order_id = ? WHERE order_id = ?", missingId, orderId)
        assertRejected(jdbc, "UPDATE order_items SET product_id = ? WHERE order_id = ?", missingId, orderId)
        assertThrows(DataIntegrityViolationException::class.java, { insertOrderItem(jdbc, orderId, productId) }, "duplicate product")
        assertRejected(jdbc, "DELETE FROM products WHERE id = ?", productId)
    }

    private fun insertOrderItem(
        jdbc: JdbcTemplate,
        orderId: UUID,
        productId: UUID,
    ) {
        jdbc.update(
            """
            INSERT INTO order_items (order_id, product_id, product_name, unit_price_in_kopecks, quantity)
            VALUES (?, ?, 'Двойной чизбургер', 19900, 1)
            """.trimIndent(),
            orderId,
            productId,
        )
    }

    private fun assertRejected(
        jdbc: JdbcTemplate,
        sql: String,
        vararg parameters: Any,
    ) {
        assertThrows(DataIntegrityViolationException::class.java, { jdbc.update(sql, *parameters) }, sql)
    }

    private fun count(
        jdbc: JdbcTemplate,
        table: String,
    ): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!

    private fun changeLog(jdbc: JdbcTemplate): List<Map<String, Any?>> = jdbc.queryForList("SELECT id, author, filename, md5sum, dateexecuted FROM databasechangelog ORDER BY orderexecuted")
}
