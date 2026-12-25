package com.devsstream.cafe.payment.domain.usecase

import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.order.domain.model.CafeOrder
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PaymentMethod
import com.devsstream.cafe.order.domain.model.PaymentPart
import com.devsstream.cafe.order.domain.repository.OrderRepository
import com.devsstream.cafe.payment.domain.model.Approved
import com.devsstream.cafe.payment.domain.model.Declined
import com.devsstream.cafe.payment.domain.model.PaymentPlan
import com.devsstream.cafe.payment.domain.model.Unknown
import com.devsstream.cafe.payment.domain.repository.CardPaymentGateway
import javax.inject.Inject

data class CheckoutCommand(
    val lines: List<OrderLine>,
    val catalog: Catalog,
    val coupon: String?,
    val plan: PaymentPlan,
    val serverTimeMillis: Long,
    val draftId: String?
)

sealed interface CheckoutResult {
    data class Success(val order: CafeOrder) : CheckoutResult
    data class Failure(val draftId: String, val message: String) : CheckoutResult
}

class CheckoutOrderUseCase @Inject constructor(
    private val repository: OrderRepository,
    private val cardPayment: CardPaymentGateway
) {
    suspend operator fun invoke(command: CheckoutCommand): CheckoutResult {
        val plan = command.plan
        val payments = buildList {
            if (plan.cardPoisha > 0) add(PaymentPart(PaymentMethod.CARD, plan.cardPoisha))
            if (plan.cashPoisha > 0) {
                add(PaymentPart(PaymentMethod.CASH, plan.cashPoisha, plan.cashTenderedPoisha))
            }
        }
        val order = repository.prepareOrder(
            command.lines,
            command.catalog,
            command.coupon,
            payments,
            command.serverTimeMillis,
            command.draftId
        )
        if (plan.cardPoisha == 0L) return CheckoutResult.Success(order)

        val ref = requireNotNull(order.cardRef) { "Missing persisted card reference" }
        return when (val result = cardPayment.charge(plan.cardPoisha, ref)) {
            is Approved -> {
                repository.completeCardOrder(order.clientId, result.authCode)
                CheckoutResult.Success(order)
            }
            is Declined -> {
                repository.failCardOrder(order.clientId)
                CheckoutResult.Failure(
                    order.clientId,
                    "Card declined: ${result.reason}. Choose another tender; your basket is safe."
                )
            }
            Unknown -> {
                repository.failCardOrder(order.clientId)
                CheckoutResult.Failure(
                    order.clientId,
                    "Card result is unknown. The saved order was not marked paid; verify the terminal before retrying."
                )
            }
        }
    }
}
