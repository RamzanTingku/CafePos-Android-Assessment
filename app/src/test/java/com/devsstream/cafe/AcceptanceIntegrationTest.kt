package com.devsstream.cafe

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkerParameters
import com.devsstream.cafe.catalog.data.CatalogFactory
import com.devsstream.cafe.core.data.remote.InMemoryFakeApi
import com.devsstream.cafe.order.data.ServerTimeStore
import com.devsstream.cafe.order.data.local.CafeDatabase
import com.devsstream.cafe.order.data.repository.OrderRepositoryImpl
import com.devsstream.cafe.order.domain.model.CafeOrder
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PaymentMethod
import com.devsstream.cafe.order.domain.model.PaymentPart
import com.devsstream.cafe.order.domain.repository.OrderRepository
import com.devsstream.cafe.order.domain.usecase.businessDate
import com.devsstream.cafe.order.domain.usecase.priceOrder
import com.devsstream.cafe.payment.data.LegacyCardPayment
import com.devsstream.cafe.payment.domain.usecase.RecoverCardOrdersUseCase
import com.devsstream.cafe.sales.data.SalesRepositoryImpl
import com.devsstream.cafe.sales.domain.repository.SalesRepository
import com.devsstream.cafe.sync.data.SyncWorker
import com.devsstream.terminal.LegacyCardTerminal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AcceptanceIntegrationTest {
    private lateinit var context: Context
    private lateinit var db: CafeDatabase
    private lateinit var terminal: LegacyCardTerminal
    private lateinit var api: InMemoryFakeApi
    private lateinit var repo: OrderRepository
    private lateinit var salesRepository: SalesRepository
    private lateinit var recoverCardOrders: RecoverCardOrdersUseCase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CafeDatabase::class.java).build()
        terminal = LegacyCardTerminal()
        api = InMemoryFakeApi(NoFailureRandom)
        repo = OrderRepositoryImpl(db, ServerTimeStore(context, api))
        salesRepository = SalesRepositoryImpl(db)
        recoverCardOrders = RecoverCardOrdersUseCase(repo, LegacyCardPayment(terminal))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun tc13_offlineSalesSyncInCreationOrderExactlyOnce() = runTest {
        val orders = List(3) { createCashOrder() }
        api.forceFailures(true)
        worker().doWork()
        assertEquals(0, api.savedOrderCount())
        assertEquals("PENDING", db.dao().order(orders.first().clientId)?.status)

        api.forceFailures(false)
        worker().doWork()

        assertEquals(3, api.savedOrderCount())
        orders.forEachIndexed { index, order ->
            val synced = db.dao().order(order.clientId)
            assertEquals("SYNCED", synced?.status)
            assertEquals("S-${(index + 1).toString().padStart(6, '0')}", synced?.serverOrderNo)
        }
    }

    @Test
    fun tc14_serverTimeControlsPriceAndBusinessDayWhenPhoneDiffers() {
        val originalZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Honolulu"))
            val serverTime = time(2026, 11, 20, 15, 30)
            val catalog = CatalogFactory.create(serverTime)
            val result = priceOrder(tc06Lines(), catalog, "DEVS10", serverTime)

            assertEquals(109_400L, result.payablePoisha)
            assertEquals("20261120", businessDate(serverTime))
        } finally {
            TimeZone.setDefault(originalZone)
        }
    }

    @Test
    fun tc15_retryAfterServerSaveReturnsDuplicateWithoutAnotherOrder() = runTest {
        val first = api.postOrder("""{"clientId":"order-1"}""", "order-1")
        val retry = api.postOrder("""{"clientId":"order-1"}""", "order-1")

        assertFalse(first.duplicate)
        assertTrue(retry.duplicate)
        assertEquals(first.serverOrderNo, retry.serverOrderNo)
        assertEquals(1, api.savedOrderCount())
    }

    @Test
    fun tc16_fiveFailuresKeepOrderVisibleAndRetryPreservesData() = runTest {
        val order = createCashOrder()
        api.forceFailures(true)
        repeat(5) { worker().doWork() }

        val failed = db.dao().order(order.clientId)
        assertEquals("FAILED", failed?.status)
        assertEquals(5, failed?.syncAttempts)
        assertEquals(1, db.dao().ordersCount())
        assertEquals(1, db.dao().lines(order.clientId).size)
        assertEquals(1, db.dao().payments(order.clientId).size)

        db.dao().retryOrder(order.clientId)
        api.forceFailures(false)
        worker().doWork()

        assertEquals("SYNCED", db.dao().order(order.clientId)?.status)
        assertEquals(1, db.dao().ordersCount())
        assertEquals(1, api.savedOrderCount())
    }

    @Test
    fun tc17_roomSummaryMatchesAppendixB() = runTest {
        repo.seedNovember20()

        val summary = salesRepository.observeSummary("20261120").first()
        val topItem = salesRepository.observeTopItem("20261120").first()
        assertEquals(465_900L, summary.payablePoisha)
        assertEquals(6, summary.orderCount)
        assertEquals(232_500L, summary.cashPoisha)
        assertEquals(233_400L, summary.cardPoisha)
        assertEquals(0, summary.unsyncedCount)
        assertEquals("Croissant", topItem?.productName)
        assertEquals(9, topItem?.units)
    }

    @Test
    fun tc18_interruptedCardRecoversWithoutAnotherCharge() = runTest {
        val serverTime = time(2026, 11, 20, 12, 0)
        val baseCatalog = CatalogFactory.create(serverTime)
        val catalog = baseCatalog.copy(
            products = baseCatalog.products.map {
                if (it.id == "americano") it.copy(basePoisha = 102_571) else it
            },
            promotions = baseCatalog.promotions.copy(orderDiscountThresholdPoisha = Long.MAX_VALUE)
        )
        val lines = listOf(OrderLine("americano", 1, "regular"))
        val payable = priceOrder(lines, catalog, null, serverTime).payablePoisha
        assertEquals(107_700L, payable)
        val prepared = repo.prepareOrder(
            lines,
            catalog,
            null,
            listOf(PaymentPart(PaymentMethod.CARD, payable)),
            serverTime
        )
        val ref = requireNotNull(prepared.cardRef)
        terminal.charge(payable, ref, object : LegacyCardTerminal.Callback {
            override fun onApproved(authCode: String) = Unit
            override fun onDeclined(reason: String) = Unit
        })

        recoverCardOrders()
        recoverCardOrders()

        assertEquals("PENDING", db.dao().order(prepared.clientId)?.status)
        assertEquals(1, terminal.attempts(ref))
        assertEquals(1, db.dao().payments(prepared.clientId).size)
        assertEquals("AUTH-RECOVERED", db.dao().payments(prepared.clientId).single().authCode)
    }

    private suspend fun createCashOrder(): CafeOrder {
        val serverTime = time(2026, 11, 20, 12, 0)
        val catalog = CatalogFactory.create(serverTime)
        val lines = listOf(OrderLine("americano", 1, "regular"))
        val payable = priceOrder(lines, catalog, null, serverTime).payablePoisha
        return repo.prepareOrder(
            lines,
            catalog,
            null,
            listOf(PaymentPart(PaymentMethod.CASH, payable)),
            serverTime
        )
    }

    private fun worker() = SyncWorker(context, mock<WorkerParameters>(), db, api, repo)

    private fun tc06Lines() = listOf(
        OrderLine("latte", 2, "large", mapOf("oat" to 1, "extra_shot" to 1, "vanilla" to 1)),
        OrderLine("croissant", 2),
        OrderLine("brownie", 2)
    )

    private fun time(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).run {
            clear()
            set(year, month - 1, day, hour, minute, 0)
            timeInMillis
        }

    @Suppress("PARAMETER_NAME_CHANGED_ON_OVERRIDE")
    private object NoFailureRandom : Random() {
        override fun nextBits(bitCount: Int): Int = 0
        override fun nextInt(bound: Int): Int = bound - 1
        override fun nextLong(from: Long, until: Long): Long = from
    }
}
