package com.devsstream.cafe.sync.data

import android.content.Context
import com.devsstream.cafe.order.data.local.CafeDatabase
import com.devsstream.cafe.order.data.local.OrderEntity
import com.devsstream.cafe.order.domain.repository.OrderRepository
import com.devsstream.cafe.sync.domain.repository.OrderSyncGateway
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import org.json.JSONArray
import org.json.JSONObject

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val db: CafeDatabase,
    private val api: OrderSyncGateway,
    private val repo: OrderRepository
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        while (true) {
            val next = db.dao().unsyncedOrders().firstOrNull { it.status != "FAILED" } ?: return Result.success()
            val attempts = next.syncAttempts + 1
            try {
                val result = api.postOrder(orderJson(next), next.clientId)
                db.dao().updateSync(next.clientId, "SYNCED", attempts, result.serverOrderNo)
                repo.refreshServerTime()
            } catch (_: Exception) {
                val status = if (attempts >= 5) "FAILED" else "PENDING"
                db.dao().updateSync(next.clientId, status, attempts, next.serverOrderNo)
                return if (attempts >= 5) Result.success() else Result.retry()
            }
        }
    }

    private suspend fun orderJson(order: OrderEntity): String {
        val lines = JSONArray()
        db.dao().lines(order.clientId).forEach { line ->
            lines.put(JSONObject()
                .put("productId", line.productId)
                .put("productName", line.productName)
                .put("sizeName", line.sizeName)
                .put("modifiers", JSONObject(line.modifiersJson))
                .put("quantity", line.quantity)
                .put("unitPoisha", line.unitPoisha))
        }
        val payments = JSONArray()
        db.dao().payments(order.clientId).forEach { payment ->
            payments.put(JSONObject()
                .put("method", payment.method)
                .put("amountPoisha", payment.amountPoisha)
                .put("tenderedPoisha", payment.tenderedPoisha)
                .put("authCode", payment.authCode))
        }
        return JSONObject()
            .put("clientId", order.clientId)
            .put("receiptNumber", order.receiptNumber)
            .put("businessDate", order.businessDate)
            .put("createdMillis", order.createdMillis)
            .put("payablePoisha", order.payablePoisha)
            .put("lines", lines)
            .put("payments", payments)
            .toString()
    }
}
