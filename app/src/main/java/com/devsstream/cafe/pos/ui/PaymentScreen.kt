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
internal fun PaymentScreen(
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
internal fun AmountField(value: String, onChange: (String) -> Unit, label: String) {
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
internal fun ChangeLabel(input: String, duePoisha: Long) {
    val tendered = parseBdtToPoisha(input.ifBlank { "0" }) ?: 0
    if (tendered >= duePoisha && duePoisha > 0) {
        Text("Change: ৳${money(tendered - duePoisha)}", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun TerminalExplainer(message: String) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, fontWeight = FontWeight.Bold)
            Text("One charge → 15 s timeout if silent → query terminal status. Rotation or process death never triggers another charge.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

