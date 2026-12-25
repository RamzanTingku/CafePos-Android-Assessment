package com.devsstream.cafe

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
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

data class CartLine(
    val key: String = UUID.randomUUID().toString(),
    val productId: String,
    val quantity: Int,
    val sizeId: String? = null,
    val modifiers: Map<String, Int> = emptyMap()
) {
    fun toOrderLine() = OrderLine(productId, quantity, sizeId, modifiers)
}

sealed interface CheckoutState {
    data object Idle : CheckoutState
    data class Processing(val message: String) : CheckoutState
    data class Success(val receiptNumber: String, val changePoisha: Long) : CheckoutState
    data class Error(val message: String) : CheckoutState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PosViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CafeDatabase,
    private val repo: PosRepository,
    private val api: InMemoryFakeApi,
    private val cardPayment: CardPayment
) : ViewModel() {
    private val summaryDay = MutableStateFlow("20261120")

    val catalog = mutableStateOf<Catalog?>(null)
    val catalogMessage = mutableStateOf<String?>(null)
    val serverTimeMillis = MutableStateFlow(repo.serverTime(context))
    val cart = mutableStateOf<List<CartLine>>(emptyList())
    val coupon = mutableStateOf("")
    val checkoutState = mutableStateOf<CheckoutState>(CheckoutState.Idle)
    val selectedSummaryDay = mutableStateOf(summaryDay.value)

    val summary = summaryDay.flatMapLatest { db.dao().summary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DaySummaryRow(0, 0, 0, 0, 0))
    val topItem = summaryDay.flatMapLatest { db.dao().topItem(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val orders = db.dao().orders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var draftId: String? = null

    init {
        viewModelScope.launch {
            repo.seedNovember20()
            repo.recoverInterruptedCardOrders()
            loadCatalog()
            enqueueSync(ExistingWorkPolicy.KEEP)
            while (true) {
                serverTimeMillis.value = repo.serverTime(context)
                delay(1_000)
            }
        }
    }

    fun loadCatalog() {
        viewModelScope.launch {
            catalogMessage.value = null
            try {
                catalog.value = api.getCatalog()
                repo.refreshServerTime(context)
                serverTimeMillis.value = repo.serverTime(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (catalog.value == null) {
                    catalog.value = CatalogFactory.create(repo.serverTime(context))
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

        checkoutState.value = CheckoutState.Processing("Saving the order securely…")
        viewModelScope.launch {
            try {
                val payments = buildList {
                    if (plan.cardPoisha > 0) add(PaymentEntity(orderClientId = "", method = "CARD", amountPoisha = plan.cardPoisha))
                    if (plan.cashPoisha > 0) add(PaymentEntity(
                        orderClientId = "",
                        method = "CASH",
                        amountPoisha = plan.cashPoisha,
                        tenderedPoisha = plan.cashTenderedPoisha
                    ))
                }
                val prepared = repo.prepareOrder(
                    cart.value.map { it.toOrderLine() },
                    currentCatalog,
                    coupon.value.trim().ifEmpty { null },
                    payments,
                    serverTimeMillis.value,
                    draftId
                )
                draftId = prepared.clientId
                if (plan.cardPoisha > 0) {
                    checkoutState.value = CheckoutState.Processing("Waiting for the card terminal…\nDo not retry this charge.")
                    val ref = prepared.cardRef ?: error("Missing persisted card reference")
                    when (val result = cardPayment.charge(plan.cardPoisha, ref)) {
                        is Approved -> completePaidOrder(prepared, result.authCode, plan.changePoisha)
                        is Declined -> {
                            repo.failCardOrder(prepared.clientId)
                            checkoutState.value = CheckoutState.Error("Card declined: ${result.reason}. Choose another tender; your basket is safe.")
                        }
                        Unknown -> {
                            repo.failCardOrder(prepared.clientId)
                            checkoutState.value = CheckoutState.Error("Card result is unknown. The saved order was not marked paid; verify the terminal before retrying.")
                        }
                    }
                } else {
                    completePaidOrder(prepared, null, plan.changePoisha)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                checkoutState.value = CheckoutState.Error(e.message ?: "The sale could not be completed. Your basket is still here.")
            }
        }
    }

    private suspend fun completePaidOrder(order: OrderEntity, authCode: String?, changePoisha: Long) {
        if (authCode != null) repo.completeCardOrder(order.clientId, authCode)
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
            db.dao().retryFailed()
            enqueueSync(ExistingWorkPolicy.REPLACE)
        }
    }

    fun retryOrder(clientId: String) {
        viewModelScope.launch {
            db.dao().retryOrder(clientId)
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
