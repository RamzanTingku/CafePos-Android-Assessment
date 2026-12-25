package com.devsstream.cafe.payment.domain.usecase

import com.devsstream.cafe.order.domain.repository.OrderRepository
import com.devsstream.cafe.payment.domain.repository.CardPaymentGateway
import javax.inject.Inject

class RecoverCardOrdersUseCase @Inject constructor(
    private val repository: OrderRepository,
    private val cardPayment: CardPaymentGateway
) {
    suspend operator fun invoke() {
        repository.cardPendingOrders().forEach { order ->
            val ref = order.cardRef ?: return@forEach
            when (cardPayment.queryStatus(ref)) {
                "APPROVED" -> repository.completeCardOrder(order.clientId, "AUTH-RECOVERED")
                else -> repository.failCardOrder(order.clientId)
            }
        }
    }
}
