package com.devsstream.cafe.payment.domain.repository

import com.devsstream.cafe.payment.domain.model.CardResult

interface CardPaymentGateway {
    suspend fun charge(amountPoisha: Long, ref: String): CardResult
    fun queryStatus(ref: String): String
}
