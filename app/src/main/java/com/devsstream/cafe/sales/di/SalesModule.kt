package com.devsstream.cafe.sales.di

import com.devsstream.cafe.sales.data.SalesRepositoryImpl
import com.devsstream.cafe.sales.domain.repository.SalesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object SalesModule {
    @Provides
    fun salesRepository(repository: SalesRepositoryImpl): SalesRepository = repository
}
