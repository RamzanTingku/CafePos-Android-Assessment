package com.devsstream.cafe.core.data.remote

import android.os.SystemClock
import com.devsstream.cafe.catalog.data.CatalogFactory
import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.catalog.domain.repository.CatalogGateway
import com.devsstream.cafe.order.domain.repository.ServerClockGateway
import com.devsstream.cafe.sync.domain.model.ServerPostResult
import com.devsstream.cafe.sync.domain.repository.OrderSyncGateway
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

interface FakeApi : CatalogGateway, OrderSyncGateway, ServerClockGateway {
    override suspend fun getCatalog(): Catalog
    override suspend fun postOrder(orderJson: String, clientId: String): ServerPostResult
}

class InMemoryFakeApi(private val random: Random = Random.Default) : FakeApi {
    private val elapsedAtCreation = SystemClock.elapsedRealtime()
    @Volatile private var serverAtCreation = System.currentTimeMillis() + 150_000L
    private val saved = ConcurrentHashMap<String, String>()
    @Volatile var catalogVersion = 1
    @Volatile var forcedFailure = false

    override suspend fun getCatalog(): Catalog {
        delayWithFailure()
        return CatalogFactory.create(serverTimeMillis(), catalogVersion)
    }

    override suspend fun postOrder(orderJson: String, clientId: String): ServerPostResult {
        delayWithFailure()
        val existing = saved[clientId]
        if (existing != null) return ServerPostResult(existing, serverTimeMillis(), true)
        val no = "S-" + (saved.size + 1).toString().padStart(6, '0')
        saved[clientId] = no
        if (random.nextInt(100) < 10) throw IOException("HTTP 500 after save")
        return ServerPostResult(no, serverTimeMillis(), false)
    }

    private suspend fun delayWithFailure() {
        kotlinx.coroutines.delay(random.nextLong(300, 2001).milliseconds)
        if (random.nextInt(100) < 20 || forcedFailure) throw IOException("network failure")
    }

    override fun serverTimeMillis(): Long = serverAtCreation + (SystemClock.elapsedRealtime() - elapsedAtCreation)

    @Synchronized
    fun setServerTime(millis: Long) {
        serverAtCreation = millis - (SystemClock.elapsedRealtime() - elapsedAtCreation)
    }

    fun forceFailures(force: Boolean) {
        forcedFailure = force
    }

    fun savedOrderCount(): Int = saved.size

    fun bumpCatalogVersion() {
        catalogVersion = 2
    }
}
