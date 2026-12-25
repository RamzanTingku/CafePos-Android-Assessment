package com.devsstream.cafe.order.domain.usecase

import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.catalog.domain.model.PromotionConfig
import com.devsstream.cafe.order.domain.model.LineBreakdown
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PriceBreakdown

private fun roundRatio(value: Long, numerator: Int, denominator: Int): Long =
    if (value <= 0) 0 else (value * numerator + denominator / 2) / denominator

fun priceOrder(lines: List<OrderLine>, catalog: Catalog, coupon: String?, serverTimeMillis: Long): PriceBreakdown {
    val promotions = catalog.promotions
    val lineBreakdowns = lines.map { line ->
        val product = catalog.product(line.productId)
        val sizePrice = line.sizeId?.let { id -> product.sizes.firstOrNull { it.id == id }?.pricePoisha ?: 0L } ?: 0L
        val optionsPrice = line.modifiers.entries.sumOf { (optionId, qty) ->
            val option = catalog.groups.flatMap { it.options }.firstOrNull { it.id == optionId }
            (option?.pricePoisha ?: 0L) * qty
        }
        val unit = product.basePoisha + sizePrice + optionsPrice
        LineBreakdown(line.productId, unit, line.quantity, unit * line.quantity)
    }

    val bakeryUnits = mutableListOf<Long>()
    lines.forEachIndexed { index, line ->
        val product = catalog.product(line.productId)
        if (product.category == promotions.bakeryCategory) {
            val lineBreakdown = lineBreakdowns[index]
            repeat(line.quantity) { bakeryUnits += lineBreakdown.unitPoisha }
        }
    }
    val freeBakeryUnits = bakeryUnits.sorted().take(bakeryUnits.size / promotions.bakeryUnitsForFree)
    val p1 = freeBakeryUnits.sumOf { it }

    val p2 = if (isHappyHour(serverTimeMillis, promotions)) lineBreakdowns
        .filter { catalog.product(it.productId).category == promotions.beverageCategory }
        .sumOf { roundRatio(it.linePoisha, promotions.happyHourPercent, 100) } else 0L

    val subtotal = lineBreakdowns.sumOf { it.linePoisha } - p1 - p2

    val t1 = if (subtotal >= promotions.orderDiscountThresholdPoisha) promotions.orderDiscountPoisha else 0L
    val couponValid = coupon.equals(promotions.couponCode, ignoreCase = true) && serverTimeMillis < promotions.couponExpiryMillis
    val c1 = if (couponValid) minOf(roundRatio(subtotal, promotions.couponPercent, 100), promotions.couponCapPoisha) else 0L
    val (discountName, discount) = if (c1 > t1) "C1" to c1 else if (t1 > 0) "T1" to t1 else null to 0L

    val discounted = subtotal - discount
    val vat = roundRatio(discounted, promotions.vatPercent, 100)
    val payable = roundToWholeBdt(discounted + vat)
    return PriceBreakdown(lineBreakdowns, p1, p2, subtotal, discountName, discount, vat, payable, coupon != null && !couponValid)
}

fun roundToWholeBdt(poisha: Long): Long = if (poisha >= 0) (poisha + 50) / 100 * 100 else ((poisha - 50) / 100) * 100

fun isHappyHour(serverTimeMillis: Long, promotions: PromotionConfig): Boolean {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Dhaka"))
    cal.timeInMillis = serverTimeMillis
    val seconds = cal.get(java.util.Calendar.HOUR_OF_DAY) * 3600 +
        cal.get(java.util.Calendar.MINUTE) * 60 + cal.get(java.util.Calendar.SECOND)
    return seconds >= promotions.happyHourStartSeconds && seconds < promotions.happyHourEndSeconds
}
