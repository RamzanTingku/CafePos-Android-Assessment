package com.devsstream.cafe.sync.di

import com.devsstream.cafe.core.data.remote.InMemoryFakeApi
import com.devsstream.cafe.sync.domain.repository.OrderSyncGateway
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    fun orderSyncGateway(api: InMemoryFakeApi): OrderSyncGateway = api
}
