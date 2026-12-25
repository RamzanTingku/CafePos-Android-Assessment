package com.devsstream.cafe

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

@Composable
private fun PosHeader(serverTimeMillis: Long, catalogVersion: Int?) {
    Surface(color = MaterialTheme.colorScheme.primary, contentColor = Color.White) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("CAFÉ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text("Counter 01 · catalog v${catalogVersion ?: "…"}", style = MaterialTheme.typography.labelMedium)
            }
            Surface(color = Color.White.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
                    Text("SERVER · DHAKA", style = MaterialTheme.typography.labelSmall)
                    Text(clockTime(serverTimeMillis), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MenuScreen(
    catalog: Catalog?,
    message: String?,
    cartCount: Int,
    payablePoisha: Long,
    onProductClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onReview: () -> Unit
) {
    var category by rememberSaveable { mutableStateOf("ALL") }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp)) {
            Text("What can we make for you?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Choose an item, customize it, then review the exact price.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (message != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }
        }
        if (catalog == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }
        val categories = listOf("ALL") + catalog.products.map { it.category }.distinct()
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories) { item ->
                FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item.categoryLabel()) })
            }
        }
        val visibleProducts = catalog.products.filter { category == "ALL" || it.category == category }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(visibleProducts, key = { it.id }) { product ->
                ElevatedCard(onClick = { onProductClick(product.id) }, modifier = Modifier.height(166.dp)) {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(product.category.categoryLabel(), Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (product.sizes.isEmpty()) "Quick customize" else "${product.sizes.size} sizes · add-ons",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("From ৳${money(product.basePoisha)}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            Text("+", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        if (cartCount > 0) {
            Surface(tonalElevation = 8.dp, shadowElevation = 8.dp) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$cartCount item${if (cartCount == 1) "" else "s"} in your basket", style = MaterialTheme.typography.labelLarge)
                        Text("৳${money(payablePoisha)} · incl. VAT & discounts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onReview) { Text("Review order →") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductConfigurationDialog(
    product: Product,
    catalog: Catalog,
    serverTimeMillis: Long,
    onDismiss: () -> Unit,
    onAdd: (OrderLine) -> Unit
) {
    var sizeId by rememberSaveable(product.id) { mutableStateOf<String?>(null) }
    var quantity by rememberSaveable(product.id) { mutableIntStateOf(1) }
    val modifiers = remember(product.id) { mutableStateMapOf<String, Int>() }
    val selection = Selection(product.id, sizeId, modifiers.filterValues { it > 0 })
    val violations = validate(selection, product, catalog)
    val preview = priceOrder(
        listOf(OrderLine(product.id, quantity, sizeId, modifiers.filterValues { it > 0 })),
        catalog,
        null,
        serverTimeMillis
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Base ৳${money(product.basePoisha)} · ${product.category.categoryLabel()}")
                if (product.sizes.isNotEmpty()) {
                    Text("1 · Choose a size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        product.sizes.forEach { size ->
                            FilterChip(
                                selected = sizeId == size.id,
                                onClick = { sizeId = size.id },
                                label = { Text("${size.name}${if (size.pricePoisha > 0) " +৳${money(size.pricePoisha)}" else ""}") }
                            )
                        }
                    }
                    violations.firstOrNull { it.ruleId == "SIZE" }?.let {
                        Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                product.modifierGroupIds.forEach { groupId ->
                    val group = catalog.group(groupId)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(group.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(group.limitLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        group.options.forEach { option ->
                            val count = modifiers[option.id] ?: 0
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(option.name)
                                    if (option.pricePoisha > 0) Text("+৳${money(option.pricePoisha)} each", style = MaterialTheme.typography.bodySmall)
                                }
                                QuantityStepper(count, { modifiers[option.id] = (count - 1).coerceAtLeast(0) }, { modifiers[option.id] = count + 1 })
                            }
                        }
                    }
                }
                if (violations.isNotEmpty()) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            violations.forEach { Text("${it.ruleId} · ${it.message}", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                } else {
                    Text("✓ All item rules satisfied", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quantity", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    QuantityStepper(quantity, { quantity = (quantity - 1).coerceAtLeast(1) }, { quantity = (quantity + 1).coerceAtMost(99) })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = violations.isEmpty(),
                onClick = { onAdd(OrderLine(product.id, quantity, sizeId, modifiers.filterValues { it > 0 })) }
            ) { Text("Add · ৳${money(preview.payablePoisha)}") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BasketScreen(
    catalog: Catalog?,
    lines: List<CartLine>,
    coupon: String,
    breakdown: PriceBreakdown?,
    onCouponChange: (String) -> Unit,
    onQuantityChange: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onBack: () -> Unit,
    onCheckout: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        SaleSteps(2)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Review your order", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Every promotion and rounding step is shown below.")
            }
            TextButton(onClick = onBack) { Text("Add items") }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(lines, key = { it.key }) { line ->
                val product = catalog?.product(line.productId)
                OutlinedCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Column(Modifier.weight(1f)) {
                                Text(product?.name ?: line.productId, fontWeight = FontWeight.Bold)
                                product?.sizes?.firstOrNull { it.id == line.sizeId }?.let { Text(it.name, style = MaterialTheme.typography.bodySmall) }
                            }
                            TextButton(onClick = { onRemove(line.key) }) { Text("Remove") }
                        }
                        if (line.modifiers.isNotEmpty()) {
                            Text(line.modifiers.entries.joinToString { (id, qty) ->
                                val name = catalog?.groups?.flatMap { it.options }?.firstOrNull { it.id == id }?.name ?: id
                                "$name ×$qty"
                            }, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            QuantityStepper(line.quantity, { onQuantityChange(line.key, -1) }, { onQuantityChange(line.key, 1) })
                            Spacer(Modifier.weight(1f))
                            val linePrice = breakdown?.lines?.getOrNull(lines.indexOf(line))?.linePoisha ?: 0
                            Text("৳${money(linePrice)}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = coupon,
                    onValueChange = onCouponChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Coupon code (optional)") },
                    placeholder = { Text("Enter a catalog promotion code") },
                    singleLine = true,
                    supportingText = {
                        if (breakdown?.couponRejected == true) Text("Coupon is invalid or expired; T1 still applies when eligible.")
                        else Text("Only one order discount applies—the larger of C1 and T1.")
                    }
                )
            }
            item { breakdown?.let { PriceBreakdownCard(it) } }
            item { Spacer(Modifier.height(8.dp)) }
        }
        Button(onClick = onCheckout, enabled = lines.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text("Continue to payment · ৳${money(breakdown?.payablePoisha ?: 0)}")
        }
    }
}

@Composable
private fun PaymentScreen(
    breakdown: PriceBreakdown?,
    checkoutState: CheckoutState,
    onBack: () -> Unit,
    onPay: (Tender, String, String) -> Unit
) {
    var tender by rememberSaveable { mutableStateOf(Tender.CASH) }
    var cashInput by rememberSaveable { mutableStateOf("") }
    var splitCardInput by rememberSaveable { mutableStateOf("") }
    val payable = breakdown?.payablePoisha ?: 0
    val splitCard = parseBdtToPoisha(splitCardInput.ifBlank { "0" }) ?: 0
    val cashDue = (payable - splitCard).coerceAtLeast(0)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SaleSteps(3)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("How will they pay?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("The sale is saved locally before it can appear as done.")
            }
            TextButton(onClick = onBack, enabled = checkoutState !is CheckoutState.Processing) { Text("Back") }
        }
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Amount due", Modifier.weight(1f))
                Text("৳${money(payable)}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tender.entries.forEach { item ->
                FilterChip(
                    selected = tender == item,
                    onClick = { tender = item },
                    label = { Text(item.name.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }
        when (tender) {
            Tender.CASH -> {
                AmountField(cashInput, { cashInput = it }, "Cash tendered")
                TextButton(onClick = { cashInput = money(payable) }) { Text("Use exact amount · ৳${money(payable)}") }
                ChangeLabel(cashInput, payable)
            }
            Tender.CARD -> TerminalExplainer("The full payable will be charged once using a persisted reference.")
            Tender.SPLIT -> {
                AmountField(splitCardInput, { splitCardInput = it }, "Card part")
                TerminalExplainer("Card is attempted first. Cash is due only after approval; a decline leaves another tender available.")
                AmountField(cashInput, { cashInput = it }, "Cash tendered")
                Text("Cash part due: ৳${money(cashDue)}", fontWeight = FontWeight.Bold)
                TextButton(onClick = { cashInput = money(cashDue) }) { Text("Use exact cash part") }
                ChangeLabel(cashInput, cashDue)
            }
        }
        if (checkoutState is CheckoutState.Error) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                Text(checkoutState.message, Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        breakdown?.let { PriceBreakdownCard(it) }
        Button(
            onClick = { onPay(tender, cashInput, splitCardInput) },
            enabled = breakdown != null && checkoutState !is CheckoutState.Processing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(when (tender) {
                Tender.CASH -> "Take cash & save order"
                Tender.CARD -> "Charge card once · ৳${money(payable)}"
                Tender.SPLIT -> "Approve card, then take cash"
            })
        }
    }
}

@Composable
private fun AmountField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        leadingIcon = { Text("৳") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true
    )
}

@Composable
private fun ChangeLabel(input: String, duePoisha: Long) {
    val tendered = parseBdtToPoisha(input.ifBlank { "0" }) ?: 0
    if (tendered >= duePoisha && duePoisha > 0) {
        Text("Change: ৳${money(tendered - duePoisha)}", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TerminalExplainer(message: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, fontWeight = FontWeight.Bold)
            Text("One charge → 15 s timeout if silent → query terminal status. Rotation or process death never triggers another charge.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun OrdersScreen(orders: List<OrderEntity>, onSync: () -> Unit, onRetry: () -> Unit, onRetryOrder: (String) -> Unit) {
    val failed = orders.count { it.status == "FAILED" }
    val pending = orders.count { it.status == "PENDING" }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Order board", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Room updates this list immediately. Paid orders sync in creation order; nothing is deleted.")
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill("$pending pending", MaterialTheme.colorScheme.tertiaryContainer)
                StatusPill("$failed failed", MaterialTheme.colorScheme.errorContainer)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSync) { Text("Sync now") }
                Button(onClick = onRetry, enabled = failed > 0) { Text("Retry failed") }
            }
        }
        items(orders, key = { it.clientId }) { order ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(order.receiptNumber, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        OrderStatus(order.status)
                    }
                    Row {
                        Text(dateTime(order.createdMillis), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text("৳${money(order.payablePoisha)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (order.syncAttempts > 0 || order.serverOrderNo != null) {
                        HorizontalDivider()
                        Text(
                            buildString {
                                append("Sync attempts: ${order.syncAttempts}")
                                order.serverOrderNo?.let { append(" · Server: $it") }
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (order.status == "FAILED") {
                        TextButton(onClick = { onRetryOrder(order.clientId) }, modifier = Modifier.align(Alignment.End)) {
                            Text("Retry this order")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryScreen(
    summary: DaySummaryRow,
    topItem: ItemUnitsRow?,
    selectedDay: String,
    serverTimeMillis: Long,
    onDaySelected: (String) -> Unit
) {
    val today = businessDay(serverTimeMillis)
    val cash = summary.cashPoisha ?: 0
    val card = summary.cardPoisha ?: 0
    val total = summary.payablePoisha ?: 0
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Daily pulse", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("A live Room Flow for one Dhaka business day, using server time.")
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedDay == "20261120", onClick = { onDaySelected("20261120") }, label = { Text("20 Nov seed") })
                FilterChip(selected = selectedDay == today, onClick = { onDaySelected(today) }, label = { Text("Server today") })
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.primary, contentColor = Color.White, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(22.dp)) {
                    Text(dayLabel(selectedDay), style = MaterialTheme.typography.labelLarge)
                    Text("৳${money(total)}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
                    Text("Total payable · ${summary.orderCount} completed order${if (summary.orderCount == 1) "" else "s"}")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Top item", topItem?.productName ?: "—", "${topItem?.units ?: 0} units sold", Modifier.weight(1f))
                MetricCard("Not synced", summary.unsyncedCount.toString(), "Saved safely on device", Modifier.weight(1f))
            }
        }
        item {
            Card {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Tender mix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Split payments are counted by their actual cash and card parts.", style = MaterialTheme.typography.bodySmall)
                    TenderBar("Cash", cash, total, MaterialTheme.colorScheme.secondary)
                    TenderBar("Card", card, total, MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                Text(
                    "Free bakery units remain included in top-item quantities. Paid, pending and failed orders count; incomplete card attempts do not.",
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, caption: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TenderBar(label: String, amount: Long, total: Long, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, Modifier.weight(1f))
            Text("৳${money(amount)}", fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(progress = { if (total > 0) (amount.toFloat() / total).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth(), color = color)
    }
}

@Composable
private fun PriceBreakdownCard(breakdown: PriceBreakdown) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Price breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            PriceRow("Lines", breakdown.lines.sumOf { it.linePoisha })
            PriceRow("P1 · Bakery 3-for-2", -breakdown.p1Poisha)
            PriceRow("P2 · Happy hour", -breakdown.p2Poisha)
            PriceRow("Subtotal", breakdown.subtotalPoisha, bold = true)
            PriceRow("${breakdown.discountName ?: "Order"} discount", -breakdown.discountPoisha)
            PriceRow("VAT", breakdown.vatPoisha)
            HorizontalDivider()
            PriceRow("Payable · rounded to whole BDT", breakdown.payablePoisha, bold = true)
        }
    }
}

@Composable
private fun PriceRow(label: String, amount: Long, bold: Boolean = false) {
    Row {
        Text(label, Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else null)
        Text("${if (amount < 0) "−" else ""}৳${money(kotlin.math.abs(amount))}", fontWeight = if (bold) FontWeight.Bold else null)
    }
}

@Composable
private fun SaleSteps(current: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Customize", "Review", "Pay").forEachIndexed { index, label ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = if (index + 1 <= current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (index + 1 <= current) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("${index + 1}", style = MaterialTheme.typography.labelLarge) }
                }
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun QuantityStepper(value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = onMinus, modifier = Modifier.size(38.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("−") }
        Text("$value", modifier = Modifier.size(28.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onPlus, modifier = Modifier.size(38.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+") }
    }
}

@Composable
private fun OrderStatus(status: String) {
    val (label, color) = when (status) {
        "SYNCED" -> "Synced" to MaterialTheme.colorScheme.secondaryContainer
        "PENDING" -> "Saved · pending" to MaterialTheme.colorScheme.tertiaryContainer
        "FAILED" -> "Sync failed · Retry" to MaterialTheme.colorScheme.errorContainer
        "CARD_PENDING" -> "Card in progress" to MaterialTheme.colorScheme.tertiaryContainer
        else -> "Payment incomplete" to MaterialTheme.colorScheme.errorContainer
    }
    StatusPill(label, color)
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(color = color, shape = CircleShape) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
    }
}

private fun ModifierGroup.limitLabel(): String = buildList {
    max?.let { add("max $it total") }
    maxDistinct?.let { add("max $it different") }
    maxPerOption?.let { add("max $it per option") }
}.joinToString(" · ").ifEmpty { "Optional add-ons" }

private fun String.categoryLabel(): String = when (this) {
    "ALL" -> "All items"
    "BEVERAGE" -> "Drinks"
    "BAKERY" -> "Bakery"
    "FOOD" -> "Food"
    else -> lowercase().replaceFirstChar { it.uppercase() }
}

private fun money(poisha: Long): String = String.format(Locale.US, "%,.2f", poisha / 100.0)

private fun clockTime(millis: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Dhaka")
}.format(Date(millis))

private fun dateTime(millis: Long): String = SimpleDateFormat("dd MMM · HH:mm", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Dhaka")
}.format(Date(millis))

private fun businessDay(millis: Long): String = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Dhaka")
}.format(Date(millis))

private fun dayLabel(day: String): String = try {
    val parser = SimpleDateFormat("yyyyMMdd", Locale.US)
    SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(parser.parse(day)!!)
} catch (_: Exception) {
    day
}
