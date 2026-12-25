package com.devsstream.cafe.order.domain.model

data class OrderLine(
    val productId: String,
    val quantity: Int,
    val sizeId: String? = null,
    val modifiers: Map<String, Int> = emptyMap()
)

data class LineBreakdown(
    val productId: String,
    val unitPoisha: Long,
    val quantity: Int,
    val linePoisha: Long
)

data class PriceBreakdown(
    val lines: List<LineBreakdown>,
    val p1Poisha: Long,
    val p2Poisha: Long,
    val subtotalPoisha: Long,
    val discountName: String?,
    val discountPoisha: Long,
    val vatPoisha: Long,
    val payablePoisha: Long,
    val couponRejected: Boolean = false
) {
    val payableBdt: Long get() = payablePoisha / 100
}

enum class PaymentMethod { CASH, CARD }

data class PaymentPart(
    val method: PaymentMethod,
    val amountPoisha: Long,
    val tenderedPoisha: Long = 0
)

data class CafeOrder(
    val clientId: String,
    val receiptNumber: String,
    val businessDate: String,
    val createdMillis: Long,
    val payablePoisha: Long,
    val status: String,
    val syncAttempts: Int = 0,
    val serverOrderNo: String? = null,
    val cardRef: String? = null
)
