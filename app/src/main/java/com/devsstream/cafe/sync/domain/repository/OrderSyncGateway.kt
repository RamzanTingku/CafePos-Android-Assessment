package com.devsstream.cafe.sync.domain.repository

import com.devsstream.cafe.sync.domain.model.ServerPostResult

interface OrderSyncGateway {
    suspend fun postOrder(orderJson: String, clientId: String): ServerPostResult
}
