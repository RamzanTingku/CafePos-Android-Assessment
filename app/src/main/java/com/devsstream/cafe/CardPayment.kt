package com.devsstream.cafe

import com.devsstream.terminal.LegacyCardTerminal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

sealed interface CardResult
data class Approved(val authCode: String) : CardResult
data class Declined(val reason: String) : CardResult
data object Unknown : CardResult

class CardPayment(private val terminal: LegacyCardTerminal) {
    suspend fun charge(amountPoisha: Long, ref: String): CardResult {
        val completed = AtomicBoolean(false)
        val result = withTimeoutOrNull(15_000L.milliseconds) {
            suspendCancellableCoroutine<CardResult> { cont ->
                terminal.charge(amountPoisha, ref, object : LegacyCardTerminal.Callback {
                    override fun onApproved(authCode: String) {
                        if (completed.compareAndSet(false, true) && cont.isActive) cont.resume(Approved(authCode))
                    }
                    override fun onDeclined(reason: String) {
                        if (completed.compareAndSet(false, true) && cont.isActive) cont.resume(Declined(reason))
                    }
                })
            }
        }
        if (result != null) return result
        return when (terminal.queryStatus(ref)) {
            "APPROVED" -> Approved("AUTH-QUERIED")
            "DECLINED" -> Declined("INSUFFICIENT_FUNDS")
            else -> Unknown
        }
    }
}
