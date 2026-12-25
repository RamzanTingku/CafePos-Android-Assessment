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
internal fun BasketScreen(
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

