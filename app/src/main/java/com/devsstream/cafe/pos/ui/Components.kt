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
internal fun PosHeader(serverTimeMillis: Long, catalogVersion: Int?) {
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
internal fun PriceBreakdownCard(breakdown: PriceBreakdown) {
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
internal fun PriceRow(label: String, amount: Long, bold: Boolean = false) {
    Row {
        Text(label, Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else null)
        Text("${if (amount < 0) "−" else ""}৳${money(kotlin.math.abs(amount))}", fontWeight = if (bold) FontWeight.Bold else null)
    }
}

@Composable
internal fun SaleSteps(current: Int) {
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
internal fun QuantityStepper(value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = onMinus, modifier = Modifier.size(38.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("−") }
        Text("$value", modifier = Modifier.size(28.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onPlus, modifier = Modifier.size(38.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+") }
    }
}

@Composable
internal fun OrderStatus(status: String) {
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
internal fun StatusPill(label: String, color: Color) {
    Surface(color = color, shape = CircleShape) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall)
    }
}

internal fun ModifierGroup.limitLabel(): String = buildList {
    max?.let { add("max $it total") }
    maxDistinct?.let { add("max $it different") }
    maxPerOption?.let { add("max $it per option") }
}.joinToString(" · ").ifEmpty { "Optional add-ons" }

internal fun String.categoryLabel(): String = when (this) {
    "ALL" -> "All items"
    "BEVERAGE" -> "Drinks"
    "BAKERY" -> "Bakery"
    "FOOD" -> "Food"
    else -> lowercase().replaceFirstChar { it.uppercase() }
}

internal fun money(poisha: Long): String = String.format(Locale.US, "%,.2f", poisha / 100.0)

internal fun clockTime(millis: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Dhaka")
}.format(Date(millis))

internal fun dateTime(millis: Long): String = SimpleDateFormat("dd MMM · HH:mm", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Dhaka")
}.format(Date(millis))

internal fun businessDay(millis: Long): String = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Dhaka")
}.format(Date(millis))

internal fun dayLabel(day: String): String = try {
    val parser = SimpleDateFormat("yyyyMMdd", Locale.US)
    SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(parser.parse(day)!!)
} catch (_: Exception) {
    day
}
