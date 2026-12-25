package com.devsstream.cafe.catalog.data

import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.catalog.domain.model.ModifierGroup
import com.devsstream.cafe.catalog.domain.model.ModifierOption
import com.devsstream.cafe.catalog.domain.model.Product
import com.devsstream.cafe.catalog.domain.model.PromotionConfig
import com.devsstream.cafe.catalog.domain.model.Rule
import com.devsstream.cafe.catalog.domain.model.SizeOption

object CatalogFactory {
    fun create(serverTimeMillis: Long, version: Int = 1): Catalog {
        val milk = ModifierGroup("milk", "Milk", max = 1, options = listOf(
            ModifierOption("oat", "Oat", 6_000),
            ModifierOption("almond", "Almond", 7_000)
        ))
        val shots = ModifierGroup("shots", "Shots", max = 2, options = listOf(
            ModifierOption("extra_shot", "Extra shot", 5_000)
        ))
        val syrup = ModifierGroup("syrup", "Syrup", maxDistinct = 2, maxPerOption = 1, options = listOf(
            ModifierOption("vanilla", "Vanilla", 3_000),
            ModifierOption("caramel", "Caramel", 3_000),
            ModifierOption("hazelnut", "Hazelnut", 3_500)
        ))
        val regular = SizeOption("regular", "Regular", 0)
        val large40 = SizeOption("large", "Large", 4_000)
        val large50 = SizeOption("large", "Large", 5_000)
        val large30 = SizeOption("large", "Large", 3_000)
        val latteBase = if (version >= 2) 24_000L else 22_000L
        val products = listOf(
            Product("americano", "Americano", "BEVERAGE", 18_000, listOf(regular, large40), listOf("milk", "shots", "syrup")),
            Product("latte", "Latte", "BEVERAGE", latteBase, listOf(regular, large50), listOf("milk", "shots", "syrup")),
            Product("iced_tea", "Iced Tea", "BEVERAGE", 12_000, listOf(regular, large30), listOf("syrup")),
            Product("chicken_sandwich", "Chicken Sandwich", "FOOD", 32_000),
            Product("veg_wrap", "Veg Wrap", "FOOD", 26_000),
            Product("croissant", "Croissant", "BAKERY", 15_000),
            Product("brownie", "Brownie", "BAKERY", 12_000)
        )
        val rules = listOf(
            Rule("R1", "requires", "hazelnut", listOf("oat", "almond")),
            Rule("R2", "excludes", "almond", listOf("caramel"))
        )
        val promotions = PromotionConfig(
            bakeryCategory = "BAKERY",
            beverageCategory = "BEVERAGE",
            bakeryUnitsForFree = 3,
            happyHourStartSeconds = 15 * 60 * 60,
            happyHourEndSeconds = 17 * 60 * 60,
            happyHourPercent = 10,
            orderDiscountThresholdPoisha = 100_000,
            orderDiscountPoisha = 8_000,
            couponCode = "DEVS10",
            couponPercent = 10,
            couponCapPoisha = 12_000,
            couponExpiryMillis = couponExpiryMillis(),
            vatPercent = 5
        )
        return Catalog(version, products, listOf(milk, shots, syrup), rules, serverTimeMillis, promotions)
    }

    private fun couponExpiryMillis(): Long {
        val zone = java.util.TimeZone.getTimeZone("Asia/Dhaka")
        val calendar = java.util.Calendar.getInstance(zone)
        calendar.clear()
        calendar.set(2026, java.util.Calendar.DECEMBER, 1, 0, 0, 0)
        return calendar.timeInMillis
    }
}
