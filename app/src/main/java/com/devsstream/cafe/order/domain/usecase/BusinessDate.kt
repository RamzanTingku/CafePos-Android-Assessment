package com.devsstream.cafe.order.domain.usecase

import java.util.Calendar
import java.util.TimeZone

fun businessDate(serverTimeMillis: Long): String {
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"))
    calendar.timeInMillis = serverTimeMillis
    val year = calendar.get(Calendar.YEAR)
    val month = (calendar.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
    val day = calendar.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
    return "$year$month$day"
}
