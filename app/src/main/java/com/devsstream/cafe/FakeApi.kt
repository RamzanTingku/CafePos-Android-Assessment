package com.devsstream.cafe

import android.os.SystemClock
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

data class ServerPostResult(val serverOrderNo: String, val serverTimeMillis: Long, val duplicate: Boolean)

interface FakeApi {
    suspend fun getCatalog(): Catalog
    suspend fun postOrder(orderJson: String, clientId: String): ServerPostResult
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

    fun serverTimeMillis(): Long = serverAtCreation + (SystemClock.elapsedRealtime() - elapsedAtCreation)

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
