package com.devsstream.cafe.catalog.domain.model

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
