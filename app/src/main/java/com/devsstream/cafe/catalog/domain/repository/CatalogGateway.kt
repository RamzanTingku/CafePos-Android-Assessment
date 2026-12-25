package com.devsstream.cafe.catalog.domain.repository

import com.devsstream.cafe.catalog.domain.model.Catalog

interface CatalogGateway {
    suspend fun getCatalog(): Catalog
}
