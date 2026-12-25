package com.devsstream.cafe.sync.domain.model

data class ServerPostResult(
    val serverOrderNo: String,
    val serverTimeMillis: Long,
    val duplicate: Boolean
)
