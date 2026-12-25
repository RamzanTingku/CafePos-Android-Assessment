package com.devsstream.cafe.order.data

import com.devsstream.cafe.order.domain.model.OrderLine
import java.util.Calendar
import java.util.TimeZone

enum class SeedTender { CASH, CARD, SPLIT }

data class SeedOrderDefinition(
    val id: String,
    val timeMillis: Long,
    val lines: List<OrderLine>,
    val coupon: String? = null,
    val tender: SeedTender = SeedTender.CASH,
    val cardPoisha: Long = 0
)

fun novemberSeedOrders(): List<SeedOrderDefinition> = listOf(
    SeedOrderDefinition("O1", seedTime(8, 40), listOf(
        OrderLine("americano", 1, "regular"), OrderLine("croissant", 1)
    )),
    SeedOrderDefinition("O2", seedTime(15, 10), listOf(
        OrderLine("latte", 1, "large", mapOf("oat" to 2)), OrderLine("brownie", 3)
    ), tender = SeedTender.CARD),
    SeedOrderDefinition("O3", seedTime(16, 59), listOf(
        OrderLine("iced_tea", 3, "large"), OrderLine("chicken_sandwich", 2)
    ), coupon = "DEVS10", tender = SeedTender.SPLIT, cardPoisha = 50_000),
    SeedOrderDefinition("O4", seedTime(17, 0), listOf(
        OrderLine("americano", 1, "large", mapOf("oat" to 1, "extra_shot" to 2, "hazelnut" to 1)),
        OrderLine("veg_wrap", 2), OrderLine("brownie", 1), OrderLine("croissant", 2)
    ), tender = SeedTender.CARD),
    SeedOrderDefinition("O5", seedTime(11, 20), listOf(
        OrderLine("latte", 1, "regular", mapOf("almond" to 1)), OrderLine("veg_wrap", 1)
    ), coupon = "DEVS10"),
    SeedOrderDefinition("O6", seedTime(15, 45), listOf(
        OrderLine("croissant", 6), OrderLine("americano", 2, "regular")
    ))
)

private fun seedTime(hour: Int, minute: Int): Long =
    Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).run {
        clear()
        set(2026, Calendar.NOVEMBER, 20, hour, minute, 0)
        timeInMillis
    }
