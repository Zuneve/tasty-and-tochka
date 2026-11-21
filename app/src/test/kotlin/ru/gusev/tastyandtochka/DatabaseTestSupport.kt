package ru.gusev.tastyandtochka

import io.grpc.Server
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.http.client.ReactorResourceFactory
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import ru.gusev.tastyandtochka.catalog.CatalogApplication
import ru.gusev.tastyandtochka.ordering.OrderingApplication
import java.net.URI
import javax.sql.DataSource

// JDBC is used only by tests to inspect data and hold independent row locks.
fun testDataSource(postgres: PostgreSQLContainer): DataSource = DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password)

fun databaseArguments(postgres: PostgreSQLContainer): Array<String> =
    arrayOf(
        "--spring.r2dbc.url=r2dbc:${postgres.jdbcUrl.removePrefix("jdbc:")}",
        "--spring.r2dbc.username=${postgres.username}",
        "--spring.r2dbc.password=${postgres.password}",
        "--spring.liquibase.url=${postgres.jdbcUrl}",
        "--spring.liquibase.user=${postgres.username}",
        "--spring.liquibase.password=${postgres.password}",
    )

fun startCatalog(postgres: PostgreSQLContainer): ConfigurableApplicationContext =
    SpringApplicationBuilder(CatalogApplication::class.java, IsolatedNetty::class.java).registerShutdownHook(false).run(
        *databaseArguments(postgres),
        "--server.port=0",
        "--catalog.grpc.port=0",
    )

fun startOrdering(
    postgres: PostgreSQLContainer,
    grpcPort: Int,
    vararg options: String,
    kafkaEnabled: Boolean = false,
): ConfigurableApplicationContext =
    SpringApplicationBuilder(OrderingApplication::class.java, IsolatedNetty::class.java).registerShutdownHook(false).run(
        *databaseArguments(postgres),
        "--server.port=0",
        "--catalog.grpc.port=$grpcPort",
        "--app.kafka.enabled=$kafkaEnabled",
        *options,
    )

@TestConfiguration(proxyBeanMethods = false)
class IsolatedNetty {
    @Bean
    fun reactorResources() = ReactorResourceFactory().apply { setUseGlobalResources(false) }
}

class TestBackend(
    postgres: PostgreSQLContainer,
    catalogPostgres: PostgreSQLContainer = postgres,
) : AutoCloseable {
    private val catalog = startCatalog(catalogPostgres)
    private val ordering =
        try {
            startOrdering(postgres, catalog.getBean(Server::class.java).port)
        } catch (failure: Exception) {
            catalog.close()
            throw failure
        }

    fun uri(path: String): URI {
        val target = if (path.startsWith("/api/v1/categories") || path.startsWith("/api/v1/products")) catalog else ordering
        return URI.create("http://localhost:${target.environment.getRequiredProperty("local.server.port")}$path")
    }

    override fun close() {
        try {
            ordering.close()
        } finally {
            catalog.close()
        }
    }
}
