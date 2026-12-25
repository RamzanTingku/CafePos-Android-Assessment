package com.devsstream.cafe.catalog.di

import com.devsstream.cafe.catalog.domain.repository.CatalogGateway
import com.devsstream.cafe.core.data.remote.InMemoryFakeApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object CatalogModule {
    @Provides
    fun catalogGateway(api: InMemoryFakeApi): CatalogGateway = api
}
