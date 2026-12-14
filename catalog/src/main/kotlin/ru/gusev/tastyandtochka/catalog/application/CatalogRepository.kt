package ru.gusev.tastyandtochka.catalog.application

import ru.gusev.tastyandtochka.catalog.domain.Category
import ru.gusev.tastyandtochka.catalog.domain.Product
import java.util.UUID

interface CatalogRepository {
    suspend fun findCategories(): List<Category>

    suspend fun findProductsByCategoryId(categoryId: UUID?): List<Product>

    suspend fun findProductsByIds(ids: Set<UUID>): List<Product>
}
