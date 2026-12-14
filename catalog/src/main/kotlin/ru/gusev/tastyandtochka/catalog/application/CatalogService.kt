package ru.gusev.tastyandtochka.catalog.application

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.gusev.tastyandtochka.catalog.api.CatalogQuery
import ru.gusev.tastyandtochka.catalog.api.ProductForOrder
import ru.gusev.tastyandtochka.catalog.domain.Category
import ru.gusev.tastyandtochka.catalog.domain.Product
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CatalogService(
    private val repository: CatalogRepository,
) : CatalogQuery {
    suspend fun listCategories(): List<Category> = repository.findCategories()

    suspend fun listProducts(categoryId: UUID?): List<Product> = repository.findProductsByCategoryId(categoryId)

    override suspend fun findProducts(ids: Set<UUID>): List<ProductForOrder> =
        repository.findProductsByIds(ids).map { product ->
            ProductForOrder(product.id, product.name, product.priceInKopecks, product.available)
        }
}
