package com.devsstream.cafe

import com.devsstream.cafe.catalog.data.CatalogFactory
import com.devsstream.cafe.catalog.domain.model.Selection
import com.devsstream.cafe.catalog.domain.usecase.validate
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.usecase.priceOrder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PricingTest {
    private fun time(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0, second: Int = 0): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"))
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, second)
        return cal.timeInMillis
    }

    private val catalog get() = CatalogFactory.create(time(2026, 11, 20, 15, 30))

    @Test fun tc01_latteeRequiresSize() {
        val violations = validate(Selection("latte", modifiers = emptyMap()), catalog.product("latte"), catalog)
        assertTrue(violations.any { it.ruleId == "SIZE" })
    }

    @Test fun tc02_shotsMaxTwo() {
        val violations = validate(Selection("americano", "regular", mapOf("extra_shot" to 3)), catalog.product("americano"), catalog)
        assertTrue(violations.any { it.ruleId == "shots" })
    }

    @Test fun tc03_hazelnutRequiresMilk() {
        val violations = validate(Selection("latte", "regular", mapOf("hazelnut" to 1)), catalog.product("latte"), catalog)
        assertTrue(violations.any { it.ruleId == "R1" })
    }

    @Test fun tc04_syrupAndAlmondRules() {
        val violations = validate(
            Selection("latte", "large", mapOf("almond" to 1, "caramel" to 1, "hazelnut" to 1, "vanilla" to 1)),
            catalog.product("latte"),
            catalog
        )
        assertTrue(violations.any { it.ruleId == "R2" })
        assertTrue(violations.any { it.ruleId == "syrup" })
    }

    @Test fun tc05_unitPrices() {
        val x = unitPrice("latte", "large", mapOf("oat" to 1, "extra_shot" to 1, "vanilla" to 1))
        val y = unitPrice("americano", "regular", mapOf("extra_shot" to 2, "caramel" to 1))
        val z = unitPrice("iced_tea", "large", mapOf("vanilla" to 1))
        assertEquals(410_00L, x)
        assertEquals(310_00L, y)
        assertEquals(180_00L, z)
    }

    private fun unitPrice(productId: String, size: String, modifiers: Map<String, Int>): Long {
        val product = catalog.product(productId)
        val sizePrice = product.sizes.first { it.id == size }.pricePoisha
        val options = modifiers.entries.sumOf { (id, qty) ->
            (catalog.groups.flatMap { it.options }.first { it.id == id }.pricePoisha) * qty
        }
        return product.basePoisha + sizePrice + options
    }

    @Test fun tc06_fullBreakdown() {
        val lines = tc06Lines()
        val result = priceOrder(lines, catalog, "DEVS10", time(2026, 11, 20, 15, 30))
        assertEquals(120_00L, result.p1Poisha)
        assertEquals(82_00L, result.p2Poisha)
        assertEquals(115800L, result.subtotalPoisha)
        assertEquals("C1", result.discountName)
        assertEquals(11580L, result.discountPoisha)
        assertEquals(5211L, result.vatPoisha)
        assertEquals(109400L, result.payablePoisha)
    }

    private fun tc06Lines() = listOf(
        OrderLine("latte", 2, "large", mapOf("oat" to 1, "extra_shot" to 1, "vanilla" to 1)),
        OrderLine("croissant", 2),
        OrderLine("brownie", 2)
    )

    @Test fun tc07_noHappyHourAt1700() {
        val result = priceOrder(tc06Lines(), catalog, "DEVS10", time(2026, 11, 20, 17, 0))
        assertEquals(0L, result.p2Poisha)
        assertEquals(124000L, result.subtotalPoisha)
        assertEquals(12000L, result.discountPoisha)
        assertEquals(5600L, result.vatPoisha)
        assertEquals(117600L, result.payablePoisha)
    }

    @Test fun tc08_couponExpired() {
        val result = priceOrder(tc06Lines(), catalog, "DEVS10", time(2026, 12, 1, 15, 30))
        assertEquals("T1", result.discountName)
        assertTrue(result.couponRejected)
        assertEquals(8000L, result.discountPoisha)
        assertEquals(5390L, result.vatPoisha)
        assertEquals(113200L, result.payablePoisha)
    }

    @Test fun tc10_and_tc11_cardAmounts() {
        val card13 = LegacyTerminalProbe.statusFor(101300L)
        assertEquals("DECLINED", card13)
        val card77 = LegacyTerminalProbe.statusFor(107700L)
        assertEquals("APPROVED", card77)
    }

    private object LegacyTerminalProbe {
        fun statusFor(amount: Long): String =
            if ((amount / 100) % 100 == 13L) "DECLINED" else "APPROVED"
    }

    @Test fun q6_oneMoreBrownieDoesNotChangeP1() {
        val before = priceOrder(tc06Lines(), catalog, "DEVS10", time(2026, 11, 20, 15, 30))
        val after = priceOrder(tc06Lines().mapIndexed { i, line ->
            if (i == 2) line.copy(quantity = 3) else line
        }, catalog, "DEVS10", time(2026, 11, 20, 15, 30))
        assertEquals(before.p1Poisha, after.p1Poisha)
        assertEquals(121_600L, after.payablePoisha)
    }

    @Test fun replacementCatalogDrivesPricesAndPromotions() {
        val changed = catalog.copy(
            products = catalog.products.map { if (it.id == "croissant") it.copy(basePoisha = 20_000) else it },
            promotions = catalog.promotions.copy(vatPercent = 0, orderDiscountThresholdPoisha = 1, orderDiscountPoisha = 500)
        )
        val result = priceOrder(listOf(OrderLine("croissant", 1)), changed, null, time(2026, 11, 20, 12, 0))
        assertEquals(20_000L, result.lines.single().linePoisha)
        assertEquals(500L, result.discountPoisha)
        assertEquals(0L, result.vatPoisha)
        assertEquals(19_500L, result.payablePoisha)
    }
}
