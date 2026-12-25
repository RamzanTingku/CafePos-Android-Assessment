package com.devsstream.cafe.sales.domain.model

data class DaySummary(
    val payablePoisha: Long,
    val orderCount: Int,
    val cashPoisha: Long,
    val cardPoisha: Long,
    val unsyncedCount: Int
)

data class ItemUnits(val productName: String?, val units: Int)
