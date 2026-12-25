package com.devsstream.cafe.order.data.repository

import androidx.room.withTransaction
import com.devsstream.cafe.catalog.data.CatalogFactory
import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.order.data.ServerTimeStore
import com.devsstream.cafe.order.data.local.CafeDatabase
import com.devsstream.cafe.order.data.local.OrderEntity
import com.devsstream.cafe.order.data.local.OrderLineEntity
import com.devsstream.cafe.order.data.local.PaymentEntity
import com.devsstream.cafe.order.data.local.toDomain
import com.devsstream.cafe.order.data.SeedTender
import com.devsstream.cafe.order.data.novemberSeedOrders
import com.devsstream.cafe.order.domain.model.CafeOrder
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PaymentMethod
import com.devsstream.cafe.order.domain.model.PaymentPart
import com.devsstream.cafe.order.domain.repository.OrderRepository
import com.devsstream.cafe.order.domain.usecase.businessDate
import com.devsstream.cafe.order.domain.usecase.priceOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OrderRepositoryImpl @Inject constructor(
    private val db: CafeDatabase,
    private val serverTimeStore: ServerTimeStore
) : OrderRepository {
    override fun serverTime(): Long = serverTimeStore.now()

    override suspend fun refreshServerTime() = serverTimeStore.refresh()

    override suspend fun prepareOrder(
        lines: List<OrderLine>,
        catalog: Catalog,
        coupon: String?,
        payments: List<PaymentPart>,
        serverTimeMillis: Long,
        draftId: String?
    ): CafeOrder {
        require(lines.isNotEmpty()) { "An order needs at least one line" }
        val breakdown = priceOrder(lines, catalog, coupon, serverTimeMillis)
        require(payments.sumOf { it.amountPoisha } == breakdown.payablePoisha) { "Payment must cover the payable" }
        val existing = draftId?.let { db.dao().order(it) }
        val date = existing?.businessDate ?: businessDate(serverTimeMillis)
        val hasCard = payments.any { it.method == PaymentMethod.CARD }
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
        val paymentEntities = payments.map {
            PaymentEntity(
                orderClientId = order.clientId,
                method = it.method.name,
                amountPoisha = it.amountPoisha,
                tenderedPoisha = it.tenderedPoisha
            )
        }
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
        }.toDomain()
    }

    override suspend fun completeCardOrder(clientId: String, authCode: String) {
        db.dao().completeCardOrder(clientId, authCode)
    }

    override suspend fun failCardOrder(clientId: String) {
        db.dao().markPaymentFailed(clientId)
    }

    override suspend fun cardPendingOrders(): List<CafeOrder> =
        db.dao().cardPendingOrders().map { it.toDomain() }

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

    override fun observeOrders(): Flow<List<CafeOrder>> = db.dao().orders().map { orders ->
        orders.map { it.toDomain() }
    }

    override suspend fun retryFailed() = db.dao().retryFailed()

    override suspend fun retryOrder(clientId: String) = db.dao().retryOrder(clientId)

    override suspend fun seedNovember20() {
        if (db.dao().ordersCount() > 0) return
        val seeds = novemberSeedOrders()
        val catalog = CatalogFactory.create(seeds.first().timeMillis)
        seeds.forEachIndexed { index, seed ->
            val price = priceOrder(seed.lines, catalog, seed.coupon, seed.timeMillis)
            val order = OrderEntity(
                clientId = seed.id,
                receiptNumber = "T1-20261120-${(index + 1).toString().padStart(4, '0')}",
                businessDate = "20261120",
                createdMillis = seed.timeMillis,
                payablePoisha = price.payablePoisha,
                status = "SYNCED"
            )
            val payments = when (seed.tender) {
                SeedTender.CASH -> listOf(PaymentEntity(
                    orderClientId = order.clientId,
                    method = PaymentMethod.CASH.name,
                    amountPoisha = price.payablePoisha
                ))
                SeedTender.CARD -> listOf(PaymentEntity(
                    orderClientId = order.clientId,
                    method = PaymentMethod.CARD.name,
                    amountPoisha = price.payablePoisha
                ))
                SeedTender.SPLIT -> listOf(
                    PaymentEntity(
                        orderClientId = order.clientId,
                        method = PaymentMethod.CARD.name,
                        amountPoisha = seed.cardPoisha
                    ),
                    PaymentEntity(
                        orderClientId = order.clientId,
                        method = PaymentMethod.CASH.name,
                        amountPoisha = price.payablePoisha - seed.cardPoisha
                    )
                )
            }
            db.dao().insertPaidOrder(order, lineSnapshots(order.clientId, seed.lines, catalog), payments)
        }
    }
}
