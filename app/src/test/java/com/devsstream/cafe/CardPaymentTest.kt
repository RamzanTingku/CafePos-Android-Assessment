package com.devsstream.cafe

import com.devsstream.cafe.payment.data.LegacyCardPayment
import com.devsstream.cafe.payment.domain.model.Approved
import com.devsstream.cafe.payment.domain.model.Declined

import com.devsstream.terminal.LegacyCardTerminal
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardPaymentTest {
    @Test
    fun tc10_declinedCardIsNotPaid() = runBlocking {
        val terminal = LegacyCardTerminal()
        val result = LegacyCardPayment(terminal).charge(101_300, "declined-ref")
        assertTrue(result is Declined)
        assertEquals("INSUFFICIENT_FUNDS", (result as Declined).reason)
        assertEquals(1, terminal.attempts("declined-ref"))
    }

    @Test
    fun tc11_duplicateCallbacksProduceOneResultAndOneCharge() = runBlocking {
        val terminal = LegacyCardTerminal()
        val result = LegacyCardPayment(terminal).charge(105_500, "duplicate-ref")
        delay(3_200)
        assertTrue(result is Approved)
        assertEquals(1, terminal.attempts("duplicate-ref"))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun tc12_silentApprovalIsQueriedAfterTimeoutWithoutAnotherCharge() = runTest {
        val terminal = LegacyCardTerminal()
        val result = async { LegacyCardPayment(terminal).charge(107_700, "silent-ref") }
        runCurrent()
        advanceTimeBy(15_000)
        runCurrent()
        assertTrue(result.await() is Approved)
        assertEquals(1, terminal.attempts("silent-ref"))
    }
}
