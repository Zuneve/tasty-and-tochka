package ru.gusev.tastyandtochka.catalog.infrastructure.persistence

import kotlinx.coroutines.reactor.awaitSingle
import org.springframework.data.annotation.Id
import org.springframework.data.domain.Sort
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate
import org.springframework.data.relational.core.mapping.Table
import org.springframework.data.relational.core.query.Criteria
import org.springframework.data.relational.core.query.Query
import org.springframework.stereotype.Repository
import ru.gusev.tastyandtochka.catalog.application.CatalogRepository
import ru.gusev.tastyandtochka.catalog.domain.Category
import ru.gusev.tastyandtochka.catalog.domain.Product
import java.util.UUID

@Repository
class PostgresCatalogRepository(
    private val template: R2dbcEntityTemplate,
) : CatalogRepository {
    override suspend fun findCategories(): List<Category> {
        val query = Query.empty().sort(Sort.by("name", "id"))
        val rows =
            template
                .select(CategoryRow::class.java)
                .matching(query)
                .all()
                .collectList()
                .awaitSingle()
        return rows.map { row -> Category(row.id, row.name) }
    }

    override suspend fun findProductsByCategoryId(categoryId: UUID?): List<Product> {
        val query =
            if (categoryId == null) {
                Query.empty()
            } else {
                Query.query(Criteria.where("categoryId").`is`(categoryId))
            }
        return findProducts(query)
    }

    override suspend fun findProductsByIds(ids: Set<UUID>): List<Product> {
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findProducts(Query.query(Criteria.where("id").`in`(ids)))
    }

    private suspend fun findProducts(query: Query): List<Product> {
        val sortedQuery = query.sort(Sort.by("name", "id"))
        val rows =
            template
                .select(ProductRow::class.java)
                .matching(sortedQuery)
                .all()
                .collectList()
                .awaitSingle()
        return rows.map { row ->
            Product(
                id = row.id,
                categoryId = row.categoryId,
                name = row.name,
                description = row.description,
                priceInKopecks = row.priceInKopecks,
                available = row.available,
            )
        }
    }
}

@Table("categories")
private data class CategoryRow(
    @Id val id: UUID,
    val name: String,
)

@Table("products")
private data class ProductRow(
    @Id val id: UUID,
    val categoryId: UUID,
    val name: String,
    val description: String?,
    val priceInKopecks: Long,
    val available: Boolean,
)
