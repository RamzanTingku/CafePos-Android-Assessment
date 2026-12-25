package com.devsstream.cafe.order.data.local

import com.devsstream.cafe.order.domain.model.CafeOrder

fun OrderEntity.toDomain() = CafeOrder(
    clientId = clientId,
    receiptNumber = receiptNumber,
    businessDate = businessDate,
    createdMillis = createdMillis,
    payablePoisha = payablePoisha,
    status = status,
    syncAttempts = syncAttempts,
    serverOrderNo = serverOrderNo,
    cardRef = cardRef
)
