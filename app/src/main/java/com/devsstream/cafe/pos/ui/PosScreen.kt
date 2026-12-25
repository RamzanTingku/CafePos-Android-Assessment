package com.devsstream.cafe.pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devsstream.cafe.catalog.domain.model.Catalog
import com.devsstream.cafe.catalog.domain.model.ModifierGroup
import com.devsstream.cafe.catalog.domain.model.Product
import com.devsstream.cafe.catalog.domain.model.Selection
import com.devsstream.cafe.catalog.domain.usecase.validate
import com.devsstream.cafe.order.domain.model.CafeOrder
import com.devsstream.cafe.order.domain.model.OrderLine
import com.devsstream.cafe.order.domain.model.PriceBreakdown
import com.devsstream.cafe.order.domain.usecase.priceOrder
import com.devsstream.cafe.payment.domain.model.Tender
import com.devsstream.cafe.payment.domain.usecase.parseBdtToPoisha
import com.devsstream.cafe.pos.presentation.CartLine
import com.devsstream.cafe.pos.presentation.CheckoutState
import com.devsstream.cafe.pos.presentation.PosViewModel
import com.devsstream.cafe.sales.domain.model.DaySummary
import com.devsstream.cafe.sales.domain.model.ItemUnits
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class PosTab(val label: String, val marker: String) {
    SALE("New sale", "01"), ORDERS("Orders", "02"), SUMMARY("Summary", "03")
}

private enum class SaleStep { MENU, BASKET, PAYMENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(viewModel: PosViewModel = hiltViewModel()) {
    val summary by viewModel.summary.collectAsState()
    val topItem by viewModel.topItem.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val serverTime by viewModel.serverTimeMillis.collectAsState()
    var tab by rememberSaveable { mutableStateOf(PosTab.SALE) }
    var saleStep by rememberSaveable { mutableStateOf(SaleStep.MENU) }
    var selectedProductId by rememberSaveable { mutableStateOf<String?>(null) }
    val catalog = viewModel.catalog.value
    val checkout = viewModel.checkoutState.value
    val breakdown = viewModel.breakdown()

    Scaffold(
        topBar = { PosHeader(serverTime, catalog?.version) },
        bottomBar = {
            NavigationBar {
                PosTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Text(item.marker, fontWeight = FontWeight.Bold) },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                PosTab.SALE -> when (saleStep) {
                    SaleStep.MENU -> MenuScreen(
                        catalog = catalog,
                        message = viewModel.catalogMessage.value,
                        cartCount = viewModel.cart.value.sumOf { it.quantity },
                        payablePoisha = breakdown?.payablePoisha ?: 0,
                        onProductClick = { selectedProductId = it },
                        onRefresh = viewModel::loadCatalog,
                        onReview = { saleStep = SaleStep.BASKET }
                    )
                    SaleStep.BASKET -> BasketScreen(
                        catalog = catalog,
                        lines = viewModel.cart.value,
                        coupon = viewModel.coupon.value,
                        breakdown = breakdown,
                        onCouponChange = { viewModel.coupon.value = it },
                        onQuantityChange = viewModel::changeQuantity,
                        onRemove = viewModel::removeLine,
                        onBack = { saleStep = SaleStep.MENU },
                        onCheckout = { saleStep = SaleStep.PAYMENT }
                    )
                    SaleStep.PAYMENT -> PaymentScreen(
                        breakdown = breakdown,
                        checkoutState = checkout,
                        onBack = { if (checkout !is CheckoutState.Processing) saleStep = SaleStep.BASKET },
                        onPay = viewModel::checkout
                    )
                }
                PosTab.ORDERS -> OrdersScreen(
                    orders = orders,
                    onSync = viewModel::syncNow,
                    onRetry = viewModel::retryFailed,
                    onRetryOrder = viewModel::retryOrder
                )
                PosTab.SUMMARY -> SummaryScreen(
                    summary = summary,
                    topItem = topItem,
                    selectedDay = viewModel.selectedSummaryDay.value,
                    serverTimeMillis = serverTime,
                    onDaySelected = viewModel::selectSummaryDay
                )
            }
        }
    }

    catalog?.products?.firstOrNull { it.id == selectedProductId }?.let { product ->
        ProductConfigurationDialog(
            product = product,
            catalog = catalog,
            serverTimeMillis = serverTime,
            onDismiss = { selectedProductId = null },
            onAdd = {
                viewModel.addToCart(it)
                selectedProductId = null
            }
        )
    }

    if (checkout is CheckoutState.Processing) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Keeping your sale safe") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator()
                    Text(checkout.message)
                }
            },
            confirmButton = {}
        )
    }
    if (checkout is CheckoutState.Success) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Payment complete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(checkout.receiptNumber, style = MaterialTheme.typography.titleMedium)
                    Text("Saved offline and queued for sync. The order is now visible in Orders and Summary.")
                    if (checkout.changePoisha > 0) {
                        Text("Change to return: ৳${money(checkout.changePoisha)}", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.resetCheckout()
                    saleStep = SaleStep.MENU
                    tab = PosTab.ORDERS
                }) { Text("View order") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.resetCheckout()
                    saleStep = SaleStep.MENU
                }) { Text("Start another sale") }
            }
        )
    }
}

