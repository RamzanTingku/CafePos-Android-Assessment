package com.devsstream.cafe

import android.content.Context
import android.os.SystemClock
import androidx.room.withTransaction
import com.devsstream.terminal.LegacyCardTerminal
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PosRepository @Inject constructor(
    private val db: CafeDatabase,
    private val api: InMemoryFakeApi,
    private val terminal: LegacyCardTerminal
) {
    fun serverTime(context: Context): Long {
        val prefs = context.getSharedPreferences("server_time", Context.MODE_PRIVATE)
        val cached = prefs.getLong("server_millis", 0)
        val elapsedAtFetch = prefs.getLong("elapsed_millis", 0)
        val elapsedNow = SystemClock.elapsedRealtime()
        return if (cached == 0L || elapsedNow < elapsedAtFetch) {
            api.serverTimeMillis().also { cacheServerTime(context, it) }
        } else {
            cached + (elapsedNow - elapsedAtFetch)
        }
    }

    fun refreshServerTime(context: Context) {
        cacheServerTime(context, api.serverTimeMillis())
    }

    private fun cacheServerTime(context: Context, serverMillis: Long) {
        context.getSharedPreferences("server_time", Context.MODE_PRIVATE).edit()
            .putLong("server_millis", serverMillis)
            .putLong("elapsed_millis", SystemClock.elapsedRealtime())
            .apply()
    }

    suspend fun prepareOrder(
        lines: List<OrderLine>,
        catalog: Catalog,
        coupon: String?,
        payments: List<PaymentEntity>,
        serverTimeMillis: Long,
        draftId: String? = null
    ): OrderEntity {
        require(lines.isNotEmpty()) { "An order needs at least one line" }
        val breakdown = priceOrder(lines, catalog, coupon, serverTimeMillis)
        require(payments.sumOf { it.amountPoisha } == breakdown.payablePoisha) { "Payment must cover the payable" }
        val existing = draftId?.let { db.dao().order(it) }
        val date = existing?.businessDate ?: businessDate(serverTimeMillis)
        val hasCard = payments.any { it.method == "CARD" }
        val order = OrderEntity(
            clientId = existing?.clientId ?: UUID.randomUUID().toString(),
            receiptNumber = existing?.receiptNumber ?: "pending",
            businessDate = date,
            createdMillis = existing?.createdMillis ?: serverTimeMillis,
            payablePoisha = breakdown.payablePoisha,
            status = if (hasCard) "CARD_PENDING" else "PENDING",
            cardRef = if (hasCard) UUID.randomUUID().toString() else null
        )
        val lineEntities = lineSnapshots(order.clientId, lines, catalog)
        val paymentEntities = payments.map { it.copy(id = 0, orderClientId = order.clientId) }
        return db.withTransaction {
            if (existing == null) {
                val count = db.dao().receiptCount("T1-$date-%")
                val numbered = order.copy(receiptNumber = "T1-$date-${(count + 1).toString().padStart(4, '0')}")
                db.dao().insertPaidOrder(numbered, lineEntities, paymentEntities)
                numbered
            } else {
                db.dao().replaceDraft(order, lineEntities, paymentEntities)
                order
            }
        }
    }

    suspend fun completeCardOrder(clientId: String, authCode: String) {
        db.dao().completeCardOrder(clientId, authCode)
    }

    suspend fun failCardOrder(clientId: String) {
        db.dao().markPaymentFailed(clientId)
    }

    suspend fun recoverInterruptedCardOrders() {
        db.dao().cardPendingOrders().forEach { order ->
            val ref = order.cardRef ?: return@forEach
            when (terminal.queryStatus(ref)) {
                "APPROVED" -> db.dao().completeCardOrder(order.clientId, "AUTH-RECOVERED")
                else -> db.dao().markPaymentFailed(order.clientId)
            }
        }
    }

    private fun lineSnapshots(clientId: String, lines: List<OrderLine>, catalog: Catalog): List<OrderLineEntity> =
        lines.map { line ->
            val product = catalog.product(line.productId)
            val size = line.sizeId?.let { id -> product.sizes.firstOrNull { it.id == id }?.pricePoisha ?: 0L } ?: 0L
            val modifier = line.modifiers.entries.sumOf { (id, qty) ->
                (catalog.groups.flatMap { it.options }.firstOrNull { it.id == id }?.pricePoisha ?: 0L) * qty
            }
            OrderLineEntity(
                orderClientId = clientId,
                productId = line.productId,
                productName = product.name,
                sizeName = line.sizeId?.let { id -> product.sizes.firstOrNull { it.id == id }?.name },
                modifiersJson = JSONObject().apply {
                    line.modifiers.forEach { (id, qty) ->
                        val option = catalog.groups.flatMap { it.options }.firstOrNull { it.id == id }
                        put(id, JSONObject().put("name", option?.name ?: id).put("quantity", qty).put("unitPoisha", option?.pricePoisha ?: 0))
                    }
                }.toString(),
                quantity = line.quantity,
                unitPoisha = product.basePoisha + size + modifier
            )
        }

    fun businessDate(serverTimeMillis: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"))
        cal.timeInMillis = serverTimeMillis
        val y = cal.get(Calendar.YEAR)
        val m = (cal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
        val d = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        return "$y$m$d"
    }

    suspend fun seedNovember20() {
        if (db.dao().ordersCount() > 0) return
        val catalog = CatalogFactory.create(serverMillis(2026, 10, 20, 8, 40))
        val seeds = listOf(
            Seed("O1", "08:40", null, listOf(OrderLine("americano", 1, "regular"), OrderLine("croissant", 1)), listOf(PaymentEntity(orderClientId="", method="CASH", amountPoisha=0))),
            Seed("O2", "15:10", null, listOf(OrderLine("latte", 1, "large", mapOf("oat" to 2)), OrderLine("brownie", 3)), listOf(PaymentEntity(orderClientId="", method="CARD", amountPoisha=0))),
            Seed("O3", "16:59", "DEVS10", listOf(OrderLine("iced_tea", 3, "large"), OrderLine("chicken_sandwich", 2)), listOf(PaymentEntity(orderClientId="", method="CARD", amountPoisha=50_000), PaymentEntity(orderClientId="", method="CASH", amountPoisha=0))),
            Seed("O4", "17:00", null, listOf(OrderLine("americano", 1, "large", mapOf("oat" to 1, "extra_shot" to 2, "hazelnut" to 1)), OrderLine("veg_wrap", 2), OrderLine("brownie", 1), OrderLine("croissant", 2)), listOf(PaymentEntity(orderClientId="", method="CARD", amountPoisha=0))),
            Seed("O5", "11:20", "DEVS10", listOf(OrderLine("latte", 1, "regular", mapOf("almond" to 1)), OrderLine("veg_wrap", 1)), listOf(PaymentEntity(orderClientId="", method="CASH", amountPoisha=0))),
            Seed("O6", "15:45", null, listOf(OrderLine("croissant", 6), OrderLine("americano", 2, "regular")), listOf(PaymentEntity(orderClientId="", method="CASH", amountPoisha=0)))
        )
        seeds.forEachIndexed { index, seed ->
            val parts = seed.time.split(":")
            val time = serverMillis(2026, 10, 20, parts[0].toInt(), parts[1].toInt())
            val price = priceOrder(seed.lines, catalog, seed.coupon, time)
            val order = OrderEntity(
                clientId = seed.name,
                receiptNumber = "T1-20261120-${(index + 1).toString().padStart(4, '0')}",
                businessDate = "20261120",
                createdMillis = time,
                payablePoisha = price.payablePoisha,
                status = "SYNCED"
            )
            val lineEntities = lineSnapshots(order.clientId, seed.lines, catalog)
            val paymentEntities = if (seed.name == "O3") {
                listOf(
                    PaymentEntity(orderClientId = order.clientId, method = "CARD", amountPoisha = 50_000),
                    PaymentEntity(orderClientId = order.clientId, method = "CASH", amountPoisha = price.payablePoisha - 50_000)
                )
            } else listOf(PaymentEntity(orderClientId = order.clientId, method = seedPayment(seed.name), amountPoisha = price.payablePoisha))
            db.dao().insertPaidOrder(order, lineEntities, paymentEntities)
        }
    }

    private data class Seed(val name: String, val time: String, val coupon: String?, val lines: List<OrderLine>, val payments: List<PaymentEntity>)
    private fun seedPayment(order: String) = if (order == "O2" || order == "O4") "CARD" else "CASH"

    private fun serverMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val zone = TimeZone.getTimeZone("Asia/Dhaka")
        val cal = Calendar.getInstance(zone)
        cal.clear()
        cal.set(year, month, day, hour, minute, 0)
        return cal.timeInMillis
    }
}
