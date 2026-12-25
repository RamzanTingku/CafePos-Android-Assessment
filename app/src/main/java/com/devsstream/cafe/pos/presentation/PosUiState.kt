package com.devsstream.cafe.pos.presentation

import com.devsstream.cafe.order.domain.model.OrderLine
import java.util.UUID

data class CartLine(
    val key: String = UUID.randomUUID().toString(),
    val productId: String,
    val quantity: Int,
    val sizeId: String? = null,
    val modifiers: Map<String, Int> = emptyMap()
) {
    fun toOrderLine() = OrderLine(productId, quantity, sizeId, modifiers)
}

sealed interface CheckoutState {
    data object Idle : CheckoutState
    data class Processing(val message: String) : CheckoutState
    data class Success(val receiptNumber: String, val changePoisha: Long) : CheckoutState
    data class Error(val message: String) : CheckoutState
}
