package com.devsstream.cafe.order.data

import android.content.Context
import android.os.SystemClock
import com.devsstream.cafe.order.domain.repository.ServerClockGateway
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServerTimeStore @Inject constructor(
    @ApplicationContext context: Context,
    private val serverClock: ServerClockGateway
) {
    private val preferences = context.getSharedPreferences("server_time", Context.MODE_PRIVATE)

    fun now(): Long {
        val cached = preferences.getLong("server_millis", 0)
        val elapsedAtFetch = preferences.getLong("elapsed_millis", 0)
        val elapsedNow = SystemClock.elapsedRealtime()
        return if (cached == 0L || elapsedNow < elapsedAtFetch) {
            serverClock.serverTimeMillis().also(::cache)
        } else {
            cached + (elapsedNow - elapsedAtFetch)
        }
    }

    fun refresh() {
        cache(serverClock.serverTimeMillis())
    }

    private fun cache(serverMillis: Long) {
        preferences.edit()
            .putLong("server_millis", serverMillis)
            .putLong("elapsed_millis", SystemClock.elapsedRealtime())
            .apply()
    }
}
