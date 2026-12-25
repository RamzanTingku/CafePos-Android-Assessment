package com.devsstream.cafe

import com.devsstream.cafe.payment.domain.model.Tender
import com.devsstream.cafe.payment.domain.usecase.parseBdtToPoisha
import com.devsstream.cafe.payment.domain.usecase.planPayment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentTest {
    @Test
    fun tc09_splitPaymentCoversPayableAndReturnsChange() {
        val plan = planPayment(Tender.SPLIT, 109_400, cashTenderedPoisha = 50_000, splitCardPoisha = 60_000)
        assertEquals(60_000, plan.cardPoisha)
        assertEquals(49_400, plan.cashPoisha)
        assertEquals(600, plan.changePoisha)
        assertEquals(109_400, plan.cardPoisha + plan.cashPoisha)
    }

    @Test
    fun cashMustCoverPayable() {
        val result = runCatching { planPayment(Tender.CASH, 10_000, cashTenderedPoisha = 9_999) }
        assertEquals("Cash tendered must cover the payable", result.exceptionOrNull()?.message)
    }

    @Test
    fun splitCardMustBeLessThanPayable() {
        val result = runCatching {
            planPayment(Tender.SPLIT, 10_000, cashTenderedPoisha = 0, splitCardPoisha = 10_000)
        }
        assertEquals("Card part must be between zero and the payable", result.exceptionOrNull()?.message)
    }

    @Test
    fun amountParserUsesExactDecimalPoisha() {
        assertEquals(47_025L, parseBdtToPoisha("470.25"))
        assertEquals(600L, parseBdtToPoisha("6"))
        assertNull(parseBdtToPoisha("1.001"))
        assertNull(parseBdtToPoisha("-1"))
    }
}
