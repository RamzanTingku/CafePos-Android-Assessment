package com.devsstream.cafe

import com.devsstream.cafe.catalog.data.CatalogFactory
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.usecase.priceOrder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AppendixAnswersTest {
    private data class Seed(
        val id: String,
        val time: Long,
        val lines: List<OrderLine>,
        val coupon: String? = null,
        val cardPoisha: Long = 0
    )

    private fun time(hour: Int, minute: Int): Long = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).run {
        clear()
        set(2026, Calendar.NOVEMBER, 20, hour, minute, 0)
        timeInMillis
    }

    private val seeds: List<Seed>
        get() = listOf(
            Seed("O1", time(8, 40), listOf(OrderLine("americano", 1, "regular"), OrderLine("croissant", 1))),
            Seed("O2", time(15, 10), listOf(OrderLine("latte", 1, "large", mapOf("oat" to 2)), OrderLine("brownie", 3)), cardPoisha = 62_100),
            Seed("O3", time(16, 59), listOf(OrderLine("iced_tea", 3, "large"), OrderLine("chicken_sandwich", 2)), "DEVS10", 50_000),
            Seed("O4", time(17, 0), listOf(
                OrderLine("americano", 1, "large", mapOf("oat" to 1, "extra_shot" to 2, "hazelnut" to 1)),
                OrderLine("veg_wrap", 2), OrderLine("brownie", 1), OrderLine("croissant", 2)
            ), cardPoisha = 121_300),
            Seed("O5", time(11, 20), listOf(OrderLine("latte", 1, "regular", mapOf("almond" to 1)), OrderLine("veg_wrap", 1)), "DEVS10"),
            Seed("O6", time(15, 45), listOf(OrderLine("croissant", 6), OrderLine("americano", 2, "regular")))
        )

    @Test
    fun appendixBAnswersMatchTheEngine() {
        val catalog = CatalogFactory.create(time(8, 40))
        val priced = seeds.map { it to priceOrder(it.lines, catalog, it.coupon, it.time) }
        assertEquals(listOf(34_700L, 62_100L, 98_800L, 121_300L, 52_000L, 97_000L), priced.map { it.second.payablePoisha })
        assertEquals(465_900L, priced.sumOf { it.second.payablePoisha })

        val card = priced.sumOf { (seed, result) -> if (seed.id == "O3") 50_000L else if (seed.cardPoisha > 0) result.payablePoisha else 0L }
        val cash = priced.sumOf { (seed, result) ->
            when (seed.id) {
                "O3" -> result.payablePoisha - 50_000
                "O2", "O4" -> 0L
                else -> result.payablePoisha
            }
        }
        assertEquals(232_500L, cash)
        assertEquals(233_400L, card)

        val units = seeds.flatMap { it.lines }
            .groupBy { it.productId }
            .mapValues { (_, lines) -> lines.sumOf { it.quantity } }
        assertEquals(9, units["croissant"])

        val tc06 = listOf(
            OrderLine("latte", 2, "large", mapOf("oat" to 1, "extra_shot" to 1, "vanilla" to 1)),
            OrderLine("croissant", 2), OrderLine("brownie", 3)
        )
        val q6 = priceOrder(tc06, catalog, "DEVS10", time(15, 30))
        assertEquals(121_600L, q6.payablePoisha)
        assertEquals(12_000L, q6.p1Poisha)

        println("Q1: " + priced.joinToString { "${it.first.id}=৳${it.second.payablePoisha / 100}" } + "; day total=৳4659")
        println("Q2: cash=৳2325; card=৳2334")
        println("Q3: Croissant, 9 units")
        println("Q4: O3 lines=1090; P1=0; P2=45; subtotal=1045; C1=104.50; VAT=47.03; payable=৳988")
        println("Q5: charge once; query status after 15 seconds; APPROVED; attempts(ref)=1")
        println("Q6: payable=৳1216; five bakery units still give floor(5/3)=1 free Brownie")
    }
}
