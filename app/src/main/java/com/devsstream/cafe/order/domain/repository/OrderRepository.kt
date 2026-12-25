package com.devsstream.cafe.order.domain.repository

import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.order.domain.model.CafeOrder
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PaymentPart
import kotlinx.coroutines.flow.Flow

interface OrderRepository {
    fun serverTime(): Long
    suspend fun refreshServerTime()
    suspend fun prepareOrder(
        lines: List<OrderLine>,
        catalog: Catalog,
        coupon: String?,
        payments: List<PaymentPart>,
        serverTimeMillis: Long,
        draftId: String? = null
    ): CafeOrder
    suspend fun completeCardOrder(clientId: String, authCode: String)
    suspend fun failCardOrder(clientId: String)
    suspend fun cardPendingOrders(): List<CafeOrder>
    suspend fun seedNovember20()
    fun observeOrders(): Flow<List<CafeOrder>>
    suspend fun retryFailed()
    suspend fun retryOrder(clientId: String)
}
