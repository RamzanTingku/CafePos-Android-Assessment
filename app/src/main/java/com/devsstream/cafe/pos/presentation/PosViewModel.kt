package com.devsstream.cafe.pos.presentation

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.devsstream.cafe.catalog.data.CatalogFactory
import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.catalog.domain.repository.CatalogGateway
import com.devsstream.cafe.order.domain.model.CafeOrder
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PriceBreakdown
import com.devsstream.cafe.order.domain.repository.OrderRepository
import com.devsstream.cafe.order.domain.usecase.priceOrder
import com.devsstream.cafe.payment.domain.model.Tender
import com.devsstream.cafe.payment.domain.usecase.CheckoutCommand
import com.devsstream.cafe.payment.domain.usecase.CheckoutOrderUseCase
import com.devsstream.cafe.payment.domain.usecase.CheckoutResult
import com.devsstream.cafe.payment.domain.usecase.RecoverCardOrdersUseCase
import com.devsstream.cafe.payment.domain.usecase.parseBdtToPoisha
import com.devsstream.cafe.payment.domain.usecase.planPayment
import com.devsstream.cafe.sales.domain.model.DaySummary
import com.devsstream.cafe.sales.domain.repository.SalesRepository
import com.devsstream.cafe.sync.data.SyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PosViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repo: OrderRepository,
    private val salesRepository: SalesRepository,
    private val catalogGateway: CatalogGateway,
    private val checkoutOrder: CheckoutOrderUseCase,
    private val recoverCardOrders: RecoverCardOrdersUseCase
) : ViewModel() {
    private val summaryDay = MutableStateFlow("20261120")

    val catalog = mutableStateOf<Catalog?>(null)
    val catalogMessage = mutableStateOf<String?>(null)
    val serverTimeMillis = MutableStateFlow(repo.serverTime())
    val cart = mutableStateOf<List<CartLine>>(emptyList())
    val coupon = mutableStateOf("")
    val checkoutState = mutableStateOf<CheckoutState>(CheckoutState.Idle)
    val selectedSummaryDay = mutableStateOf(summaryDay.value)

    val summary = summaryDay.flatMapLatest { salesRepository.observeSummary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DaySummary(0, 0, 0, 0, 0))
    val topItem = summaryDay.flatMapLatest { salesRepository.observeTopItem(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val orders = repo.observeOrders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var draftId: String? = null

    init {
        viewModelScope.launch {
            repo.seedNovember20()
            recoverCardOrders()
            loadCatalog()
            enqueueSync(ExistingWorkPolicy.KEEP)
            while (true) {
                serverTimeMillis.value = repo.serverTime()
                delay(1_000)
            }
        }
    }

    fun loadCatalog() {
        viewModelScope.launch {
            catalogMessage.value = null
            try {
                catalog.value = catalogGateway.getCatalog()
                repo.refreshServerTime()
                serverTimeMillis.value = repo.serverTime()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (catalog.value == null) {
                    catalog.value = CatalogFactory.create(repo.serverTime())
                    catalogMessage.value = "Catalog cached offline · tap Refresh when connected"
                } else {
                    catalogMessage.value = "Could not refresh · catalog v${catalog.value?.version} is still available"
                }
            }
        }
    }

    fun addToCart(line: OrderLine) {
        val existing = cart.value.firstOrNull {
            it.productId == line.productId && it.sizeId == line.sizeId && it.modifiers == line.modifiers
        }
        cart.value = if (existing == null) {
            cart.value + CartLine(
                productId = line.productId,
                quantity = line.quantity,
                sizeId = line.sizeId,
                modifiers = line.modifiers
            )
        } else {
            cart.value.map { if (it.key == existing.key) it.copy(quantity = it.quantity + line.quantity) else it }
        }
        checkoutState.value = CheckoutState.Idle
    }

    fun changeQuantity(key: String, delta: Int) {
        cart.value = cart.value.mapNotNull { line ->
            if (line.key != key) line else {
                val quantity = line.quantity + delta
                if (quantity <= 0) null else line.copy(quantity = quantity.coerceAtMost(99))
            }
        }
    }

    fun removeLine(key: String) {
        cart.value = cart.value.filterNot { it.key == key }
    }

    fun breakdown(): PriceBreakdown? {
        val currentCatalog = catalog.value ?: return null
        if (cart.value.isEmpty()) return null
        return priceOrder(
            cart.value.map { it.toOrderLine() },
            currentCatalog,
            coupon.value.trim().ifEmpty { null },
            serverTimeMillis.value
        )
    }

    fun checkout(tender: Tender, cashInput: String, splitCardInput: String) {
        if (checkoutState.value is CheckoutState.Processing) return
        val currentCatalog = catalog.value ?: return
        val currentBreakdown = breakdown() ?: run {
            checkoutState.value = CheckoutState.Error("Add at least one item before checkout")
            return
        }
        val cashTendered = cashInput.ifBlank { "0" }.let(::parseBdtToPoisha)
        val splitCard = splitCardInput.ifBlank { "0" }.let(::parseBdtToPoisha)
        if (cashTendered == null || splitCard == null) {
            checkoutState.value = CheckoutState.Error("Enter amounts in BDT with at most two decimal places")
            return
        }
        val plan = try {
            planPayment(tender, currentBreakdown.payablePoisha, cashTendered, splitCard)
        } catch (e: IllegalArgumentException) {
            checkoutState.value = CheckoutState.Error(e.message ?: "Check the payment amounts")
            return
        }

        checkoutState.value = CheckoutState.Processing(
            if (plan.cardPoisha > 0) "Saving securely, then contacting the card terminal once…"
            else "Saving the order securely…"
        )
        viewModelScope.launch {
            try {
                val result = checkoutOrder(
                    CheckoutCommand(
                        lines = cart.value.map { it.toOrderLine() },
                        catalog = currentCatalog,
                        coupon = coupon.value.trim().ifEmpty { null },
                        plan = plan,
                        serverTimeMillis = serverTimeMillis.value,
                        draftId = draftId
                    )
                )
                when (result) {
                    is CheckoutResult.Success -> completePaidOrder(result.order, plan.changePoisha)
                    is CheckoutResult.Failure -> {
                        draftId = result.draftId
                        checkoutState.value = CheckoutState.Error(result.message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                checkoutState.value = CheckoutState.Error(e.message ?: "The sale could not be completed. Your basket is still here.")
            }
        }
    }

    private fun completePaidOrder(order: CafeOrder, changePoisha: Long) {
        selectedSummaryDay.value = order.businessDate
        summaryDay.value = order.businessDate
        checkoutState.value = CheckoutState.Success(order.receiptNumber, changePoisha)
        cart.value = emptyList()
        coupon.value = ""
        draftId = null
        enqueueSync(ExistingWorkPolicy.KEEP)
    }

    fun resetCheckout() {
        checkoutState.value = CheckoutState.Idle
    }

    fun selectSummaryDay(day: String) {
        selectedSummaryDay.value = day
        summaryDay.value = day
    }

    fun syncNow() = enqueueSync(ExistingWorkPolicy.KEEP)

    fun retryFailed() {
        viewModelScope.launch {
            repo.retryFailed()
            enqueueSync(ExistingWorkPolicy.REPLACE)
        }
    }

    fun retryOrder(clientId: String) {
        viewModelScope.launch {
            repo.retryOrder(clientId)
            enqueueSync(ExistingWorkPolicy.REPLACE)
        }
    }

    private fun enqueueSync(policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("cafe-order-sync", policy, request)
    }
}
