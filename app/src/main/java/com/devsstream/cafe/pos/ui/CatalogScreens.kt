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

@Composable
internal fun MenuScreen(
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
internal fun ProductConfigurationDialog(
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

