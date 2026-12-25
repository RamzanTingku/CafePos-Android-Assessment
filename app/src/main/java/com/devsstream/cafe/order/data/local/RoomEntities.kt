package com.devsstream.cafe.order.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "orders", indices = [Index(value = ["receiptNumber"], unique = true)])
data class OrderEntity(
    @PrimaryKey val clientId: String,
    val receiptNumber: String,
    val businessDate: String,
    val createdMillis: Long,
    val payablePoisha: Long,
    val status: String,
    val syncAttempts: Int = 0,
    val serverOrderNo: String? = null,
    val cardRef: String? = null
)

@Entity(
    tableName = "order_lines",
    foreignKeys = [ForeignKey(entity = OrderEntity::class, parentColumns = ["clientId"], childColumns = ["orderClientId"], onDelete = ForeignKey.CASCADE)]
)
data class OrderLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(index = true) val orderClientId: String,
    val productId: String,
    val productName: String,
    val sizeName: String? = null,
    val modifiersJson: String = "{}",
    val quantity: Int,
    val unitPoisha: Long
)

@Entity(
    tableName = "payments",
    foreignKeys = [ForeignKey(entity = OrderEntity::class, parentColumns = ["clientId"], childColumns = ["orderClientId"], onDelete = ForeignKey.CASCADE)]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(index = true) val orderClientId: String,
    val method: String,
    val amountPoisha: Long,
    val tenderedPoisha: Long = 0,
    val authCode: String? = null
)

data class DaySummaryRow(
    val payablePoisha: Long?,
    val orderCount: Int,
    val cashPoisha: Long?,
    val cardPoisha: Long?,
    val unsyncedCount: Int
)

data class ItemUnitsRow(val productName: String?, val units: Int?)

@Dao
interface CafeDao {
    @Insert suspend fun insertOrder(order: OrderEntity): Long
    @Insert suspend fun insertLines(lines: List<OrderLineEntity>)
    @Insert suspend fun insertPayments(payments: List<PaymentEntity>)
    @Transaction
    suspend fun insertPaidOrder(order: OrderEntity, lines: List<OrderLineEntity>, payments: List<PaymentEntity>) {
        insertOrder(order); insertLines(lines); insertPayments(payments)
    }

    @Query("DELETE FROM order_lines WHERE orderClientId = :clientId")
    suspend fun deleteDraftLines(clientId: String)
    @Query("DELETE FROM payments WHERE orderClientId = :clientId")
    suspend fun deleteDraftPayments(clientId: String)
    @Query("UPDATE orders SET status = :status, payablePoisha = :payablePoisha, cardRef = :cardRef WHERE clientId = :clientId")
    suspend fun updateDraft(clientId: String, status: String, payablePoisha: Long, cardRef: String?)
    @Transaction
    suspend fun replaceDraft(order: OrderEntity, lines: List<OrderLineEntity>, payments: List<PaymentEntity>) {
        updateDraft(order.clientId, order.status, order.payablePoisha, order.cardRef)
        deleteDraftLines(order.clientId)
        deleteDraftPayments(order.clientId)
        insertLines(lines)
        insertPayments(payments)
    }

    @Query("UPDATE orders SET status = 'PENDING' WHERE clientId = :clientId")
    suspend fun markPaid(clientId: String)
    @Query("UPDATE payments SET authCode = :authCode WHERE orderClientId = :clientId AND method = 'CARD'")
    suspend fun recordCardAuthorization(clientId: String, authCode: String)
    @Transaction
    suspend fun completeCardOrder(clientId: String, authCode: String) {
        recordCardAuthorization(clientId, authCode)
        markPaid(clientId)
    }
    @Query("UPDATE orders SET status = 'PAYMENT_FAILED' WHERE clientId = :clientId AND status = 'CARD_PENDING'")
    suspend fun markPaymentFailed(clientId: String)
    @Query("SELECT * FROM orders WHERE status = 'CARD_PENDING' ORDER BY createdMillis ASC")
    suspend fun cardPendingOrders(): List<OrderEntity>
    @Query("SELECT * FROM orders WHERE clientId = :clientId")
    suspend fun order(clientId: String): OrderEntity?
    @Query("SELECT * FROM order_lines WHERE orderClientId = :clientId ORDER BY id ASC")
    suspend fun lines(clientId: String): List<OrderLineEntity>
    @Query("SELECT * FROM payments WHERE orderClientId = :clientId ORDER BY id ASC")
    suspend fun payments(clientId: String): List<PaymentEntity>

    @Query("SELECT * FROM orders WHERE status IN ('PENDING', 'FAILED') ORDER BY createdMillis ASC, rowid ASC")
    suspend fun unsyncedOrders(): List<OrderEntity>
    @Query("UPDATE orders SET status = :status, syncAttempts = :attempts, serverOrderNo = :serverNo WHERE clientId = :clientId")
    suspend fun updateSync(clientId: String, status: String, attempts: Int, serverNo: String?)
    @Query("UPDATE orders SET status='PENDING', syncAttempts=0 WHERE status='FAILED'")
    suspend fun retryFailed()
    @Query("UPDATE orders SET status='PENDING', syncAttempts=0 WHERE clientId=:clientId AND status='FAILED'")
    suspend fun retryOrder(clientId: String)
    @Query("SELECT * FROM orders ORDER BY createdMillis DESC")
    fun orders(): Flow<List<OrderEntity>>
    @Query("SELECT COUNT(*) FROM orders")
    suspend fun ordersCount(): Int
    @Query("""
        SELECT COALESCE(SUM(o.payablePoisha),0) AS payablePoisha,
               COUNT(*) AS orderCount,
               (SELECT COALESCE(SUM(p.amountPoisha),0) FROM payments p JOIN orders po ON po.clientId=p.orderClientId WHERE po.businessDate=:day AND po.status IN ('PENDING', 'SYNCED', 'FAILED') AND p.method='CASH') AS cashPoisha,
               (SELECT COALESCE(SUM(p.amountPoisha),0) FROM payments p JOIN orders po ON po.clientId=p.orderClientId WHERE po.businessDate=:day AND po.status IN ('PENDING', 'SYNCED', 'FAILED') AND p.method='CARD') AS cardPoisha,
               SUM(CASE WHEN o.status != 'SYNCED' THEN 1 ELSE 0 END) AS unsyncedCount
        FROM orders o WHERE o.businessDate=:day AND o.status IN ('PENDING', 'SYNCED', 'FAILED')
    """)
    fun summary(day: String): Flow<DaySummaryRow>
    @Query("SELECT COUNT(*) FROM orders WHERE receiptNumber LIKE :prefix")
    suspend fun receiptCount(prefix: String): Int
    @Query("SELECT l.productName AS productName, SUM(l.quantity) AS units FROM order_lines l JOIN orders o ON o.clientId=l.orderClientId WHERE o.businessDate=:day AND o.status IN ('PENDING', 'SYNCED', 'FAILED') GROUP BY l.productId ORDER BY units DESC, l.productName ASC LIMIT 1")
    fun topItem(day: String): Flow<ItemUnitsRow?>
}

@Database(entities = [OrderEntity::class, OrderLineEntity::class, PaymentEntity::class], version = 3, exportSchema = false)
abstract class CafeDatabase : RoomDatabase() {
    abstract fun dao(): CafeDao
}
