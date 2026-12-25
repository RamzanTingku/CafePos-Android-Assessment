package com.devsstream.cafe.order.domain.repository

interface ServerClockGateway {
    fun serverTimeMillis(): Long
}
