package com.devsstream.cafe

data class SizeOption(val id: String, val name: String, val pricePoisha: Long)
data class ModifierOption(val id: String, val name: String, val pricePoisha: Long)
data class ModifierGroup(
    val id: String,
    val name: String,
    val max: Int? = null,
    val maxDistinct: Int? = null,
    val maxPerOption: Int? = null,
    val options: List<ModifierOption>
)
data class Rule(val id: String, val type: String, val optionId: String, val targets: List<String>)
data class Product(
    val id: String,
    val name: String,
    val category: String,
    val basePoisha: Long,
    val sizes: List<SizeOption> = emptyList(),
    val modifierGroupIds: List<String> = emptyList()
)
data class PromotionConfig(
    val bakeryCategory: String,
    val beverageCategory: String,
    val bakeryUnitsForFree: Int,
    val happyHourStartSeconds: Int,
    val happyHourEndSeconds: Int,
    val happyHourPercent: Int,
    val orderDiscountThresholdPoisha: Long,
    val orderDiscountPoisha: Long,
    val couponCode: String,
    val couponPercent: Int,
    val couponCapPoisha: Long,
    val couponExpiryMillis: Long,
    val vatPercent: Int
)

data class Catalog(
    val version: Int,
    val products: List<Product>,
    val groups: List<ModifierGroup>,
    val rules: List<Rule>,
    val serverTimeMillis: Long,
    val promotions: PromotionConfig
) {
    fun product(id: String) = products.first { it.id == id }
    fun group(id: String) = groups.first { it.id == id }
}
data class Selection(val productId: String, val sizeId: String? = null, val modifiers: Map<String, Int>)

data class Violation(val ruleId: String, val message: String)

fun validate(selection: Selection, product: Product, catalog: Catalog): List<Violation> {
    val violations = mutableListOf<Violation>()
    val choices = selection.modifiers
    val allowedGroups = product.modifierGroupIds.toSet()

    if (product.sizes.isNotEmpty() && (selection.sizeId == null || product.sizes.none { it.id == selection.sizeId })) {
        violations += Violation("SIZE", "${product.name}: exactly one size is required")
    }

    for (group in catalog.groups) {
        if (group.id !in allowedGroups) continue
        val quantities = choices.filterKeys { key -> group.options.any { it.id == key } }
        val total = quantities.values.sum()
        group.max?.let { if (total > it) violations += Violation(group.id, "${group.name}: maximum $it units") }
        val distinct = quantities.count { it.value > 0 }
        group.maxDistinct?.let { if (distinct > it) violations += Violation(group.id, "${group.name}: maximum $it different options") }
        group.maxPerOption?.let { limit ->
            quantities.filter { it.value > limit }.forEach { (id, _) ->
                val name = group.options.first { it.id == id }.name
                violations += Violation(group.id, "$name: maximum $limit per option")
            }
        }
    }

    for (rule in catalog.rules) {
        val selected = choices.filterValues { it > 0 }.keys
        if (rule.optionId !in selected) continue
        when (rule.type) {
            "requires" -> if (rule.targets.none { it in selected }) {
                violations += Violation(rule.id, "${rule.optionIdName(catalog)} requires one of ${rule.targets.joinToString { it.optionName(catalog) }}")
            }
            "excludes" -> {
                val conflict = rule.targets.filter { it in selected }
                if (conflict.isNotEmpty()) violations += Violation(rule.id, "${rule.optionIdName(catalog)} excludes ${conflict.joinToString { it.optionName(catalog) }}")
            }
        }
    }
    return violations
}

private fun String.optionName(catalog: Catalog) = catalog.groups.flatMap { it.options }.firstOrNull { it.id == this }?.name ?: this
private fun Rule.optionIdName(catalog: Catalog) = optionId.optionName(catalog)

data class OrderLine(val productId: String, val quantity: Int, val sizeId: String? = null, val modifiers: Map<String, Int> = emptyMap())
data class LineBreakdown(val productId: String, val unitPoisha: Long, val quantity: Int, val linePoisha: Long)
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

fun couponExpiryMillis(): Long {
    val zone = java.util.TimeZone.getTimeZone("Asia/Dhaka")
    val cal = java.util.Calendar.getInstance(zone)
    cal.clear()
    cal.set(2026, java.util.Calendar.DECEMBER, 1, 0, 0, 0)
    return cal.timeInMillis
}
