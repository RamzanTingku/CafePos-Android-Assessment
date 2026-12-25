package com.devsstream.cafe.core.di

import com.devsstream.cafe.core.data.remote.InMemoryFakeApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FakeApiModule {
    @Provides
    @Singleton
    fun fakeApi(): InMemoryFakeApi = InMemoryFakeApi()
}
