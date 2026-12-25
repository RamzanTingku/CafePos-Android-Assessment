package com.devsstream.cafe

import java.math.BigDecimal

enum class Tender { CASH, CARD, SPLIT }

data class PaymentPlan(
    val cardPoisha: Long,
    val cashPoisha: Long,
    val cashTenderedPoisha: Long,
    val changePoisha: Long
)

fun planPayment(
    tender: Tender,
    payablePoisha: Long,
    cashTenderedPoisha: Long = 0,
    splitCardPoisha: Long = 0
): PaymentPlan {
    require(payablePoisha > 0) { "The basket is empty" }
    return when (tender) {
        Tender.CASH -> {
            require(cashTenderedPoisha >= payablePoisha) { "Cash tendered must cover the payable" }
            PaymentPlan(0, payablePoisha, cashTenderedPoisha, cashTenderedPoisha - payablePoisha)
        }
        Tender.CARD -> PaymentPlan(payablePoisha, 0, 0, 0)
        Tender.SPLIT -> {
            require(splitCardPoisha > 0 && splitCardPoisha < payablePoisha) { "Card part must be between zero and the payable" }
            val cashPart = payablePoisha - splitCardPoisha
            require(cashTenderedPoisha >= cashPart) { "Cash tendered must cover the remaining $cashPart poisha" }
            PaymentPlan(splitCardPoisha, cashPart, cashTenderedPoisha, cashTenderedPoisha - cashPart)
        }
    }
}

fun parseBdtToPoisha(value: String): Long? = try {
    BigDecimal(value.trim()).movePointRight(2).longValueExact().takeIf { it >= 0 }
} catch (_: ArithmeticException) {
    null
} catch (_: NumberFormatException) {
    null
}
