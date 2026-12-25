package com.devsstream.cafe.payment.domain.model

enum class Tender { CASH, CARD, SPLIT }

data class PaymentPlan(
    val cardPoisha: Long,
    val cashPoisha: Long,
    val cashTenderedPoisha: Long,
    val changePoisha: Long
)

sealed interface CardResult
data class Approved(val authCode: String) : CardResult
data class Declined(val reason: String) : CardResult
data object Unknown : CardResult
