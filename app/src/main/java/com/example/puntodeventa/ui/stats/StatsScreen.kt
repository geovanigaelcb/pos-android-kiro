package com.example.puntodeventa.ui.stats

import android.content.ContentResolver
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.ProductSaleSummary
import com.example.puntodeventa.data.local.Debt
import com.example.puntodeventa.data.model.ProfitSummary
import com.example.puntodeventa.data.model.STATUS_CANCELLED
import com.example.puntodeventa.data.model.isOwed
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.IconBadge
import com.example.puntodeventa.ui.common.OptionTile
import com.example.puntodeventa.ui.common.ScreenHeader
import com.example.puntodeventa.ui.pos.CategoryChip
import kotlin.math.abs
import kotlinx.coroutines.flow.StateFlow

private val PENDING_COLOR = Color(0xFFE08A3C)

@Composable
fun StatsScreen(
    uiState: StatsUiState,
    allOrders: StateFlow<List<OrderEntity>?>,
    onFilterChange: (TimeFilter) -> Unit,
    onDateRangeSelected: (Long, Long) -> Unit,
    onDateRangePickerDismissed: () -> Unit,
    onChartModeChange: (ChartMode) -> Unit,
    onExportUriReceived: (Uri, ContentResolver) -> Unit,
    onUserMessageShown: () -> Unit,
    onMarkPaid: (String, PaymentMethod) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var charging by remember { mutableStateOf<Debt?>(null) }
    var showingAll by remember { mutableStateOf(false) }
    var showingAllProducts by remember { mutableStateOf(false) }

    // SAF destination picker for the CSV report. A cancelled picker returns a null Uri.
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) onExportUriReceived(uri, context.contentResolver)
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onUserMessageShown()
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader(
            "Estadísticas",
            StatsFormatters.formatRangeLabel(uiState.rangeStartMillis, uiState.rangeEndMillis)
                .takeIf { uiState.selectedFilter == TimeFilter.CUSTOM }
                ?: "Cuánto vendiste y qué se vende más"
        ) {
            // Also up here: a long list of unpaid orders pushes the recent ones far down.
            FilledTonalButton(onClick = { showingAll = true }) {
                Icon(Icons.Rounded.Receipt, contentDescription = null)
                Text("Ver pedidos", Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(
                onClick = { exportLauncher.launch(StatsViewModel.exportFileName()) },
                enabled = !uiState.isExporting
            ) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null)
                Text("Guardar reporte", Modifier.padding(start = 8.dp))
            }
        }
        LazyRow(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(TimeFilter.entries.toList()) { filter ->
                CategoryChip(
                    label = if (filter == TimeFilter.CUSTOM) "Elegir fechas" else filter.label,
                    selected = filter == uiState.selectedFilter,
                    onClick = { onFilterChange(filter) }
                )
            }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            uiState.errorMessage?.let {
                Text("No se pudieron leer las ventas: $it", color = MaterialTheme.colorScheme.error)
            }
            Metrics(uiState)
            PaymentTotals(uiState)
            ProfitCard(uiState.profit)
            if (uiState.pendingOrders.isNotEmpty()) {
                PendingSection(uiState.pendingOrders) { charging = it }
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatsCard(Modifier.weight(1.6f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardTitle("Ventas en el tiempo", Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChartMode.entries.forEach { mode ->
                                CategoryChip(mode.label, mode == uiState.chartMode) { onChartModeChange(mode) }
                            }
                        }
                    }
                    SalesTrendChart(series = uiState.trendSeries, mode = uiState.chartMode)
                }
                StatsCard(Modifier.weight(1f).fillMaxHeight()) {
                    CardTitle("Cómo te pagaron")
                    PaymentMethodDonut(slices = uiState.paymentBreakdown, totalRevenue = uiState.totalRevenue)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatsCard(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardTitle("Lo más vendido", Modifier.weight(1f))
                        if (uiState.topProducts.size > TOP_SHOWN) {
                            FilledTonalButton(onClick = { showingAllProducts = true }) { Text("Ver más") }
                        }
                    }
                    TopProducts(uiState.topProducts.take(TOP_SHOWN), best = uiState.topProducts.firstBest())
                }
                StatsCard(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardTitle("Últimos pedidos", Modifier.weight(1f))
                        if (uiState.recentOrders.isNotEmpty()) {
                            FilledTonalButton(onClick = { showingAll = true }) { Text("Ver más") }
                        }
                    }
                    val oneDay = uiState.selectedFilter == TimeFilter.TODAY ||
                        uiState.selectedFilter == TimeFilter.YESTERDAY
                    RecentOrders(uiState.recentOrders, showDate = !oneDay)
                }
            }
            // The tablet's own buttons sit over the bottom of the screen: the last cards go above them.
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }

    if (showingAllProducts) {
        AllProductsDialog(
            products = uiState.topProducts,
            period = if (uiState.selectedFilter == TimeFilter.CUSTOM) {
                StatsFormatters.formatRangeLabel(uiState.rangeStartMillis, uiState.rangeEndMillis)
            } else {
                uiState.selectedFilter.label
            },
            onDismiss = { showingAllProducts = false }
        )
    }

    if (showingAll) {
        AllOrdersDialog(
            orders = allOrders,
            period = if (uiState.selectedFilter == TimeFilter.CUSTOM) {
                StatsFormatters.formatRangeLabel(uiState.rangeStartMillis, uiState.rangeEndMillis)
            } else {
                uiState.selectedFilter.label
            },
            onDismiss = { showingAll = false }
        )
    }

    charging?.let { debt ->
        val order = debt.order
        AppDialog(onDismiss = { charging = null }) {
            DialogHeader(
                icon = Icons.Rounded.Payments,
                title = "¿Cómo te pagó?",
                subtitle = "${StatsFormatters.displayCustomerName(order.customerName)} · " +
                    StatsFormatters.formatCurrency(debt.owed),
                onClose = { charging = null }
            )
            PaymentMethod.entries.forEach { method ->
                OptionTile(method.icon, method.displayName, "Marcar como pagado", {
                    onMarkPaid(order.id, method)
                    charging = null
                })
            }
        }
    }

    if (uiState.showDateRangePicker) {
        DateRangePickerDialog(
            onConfirm = onDateRangeSelected,
            onDismiss = onDateRangePickerDismissed,
            initialStartMillis = uiState.customStartMillis,
            initialEndMillis = uiState.customEndMillis
        )
    }
}

@Composable
private fun StatsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = modifier)
}

@Composable
private fun Metrics(state: StatsUiState) {
    val pending = state.pendingOrders.sumOf { it.owed }
    InRows(4, 220) { index, tile ->
        when (index) {
        0 -> MetricTile(
            Icons.Rounded.Payments, "Cobrado",
            StatsFormatters.formatCurrency(state.totalRevenue), tile, state.revenueDelta
        )
        1 -> MetricTile(
            Icons.Rounded.Receipt, "Pedidos con pago",
            StatsFormatters.formatCount(state.orderCount).substringBefore(" "), tile, state.orderCountDelta
        )
        2 -> MetricTile(
            Icons.Rounded.ShowChart, "Promedio por pedido",
            StatsFormatters.formatCurrency(state.averageTicket), tile, state.averageTicketDelta
        )
        else -> MetricTile(
            Icons.Rounded.HourglassBottom, "Te deben",
            StatsFormatters.formatCurrency(pending), tile,
            note = "${state.pendingOrders.size} pedido(s), de cualquier fecha",
            tint = PENDING_COLOR
        )
        }
    }
}

/** [count] equal tiles side by side, or two per row when they would be narrower than [minWidth] dp and cut the amounts. */
@Composable
private fun InRows(count: Int, minWidth: Int, tile: @Composable (Int, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = if (maxWidth / count < minWidth.dp) 2 else count
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            (0 until count).chunked(perRow).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

private val PaymentMethod.icon: ImageVector
    get() = when (this) {
        PaymentMethod.CASH -> Icons.Rounded.Payments
        PaymentMethod.CARD -> Icons.Rounded.CreditCard
        PaymentMethod.TRANSFER -> Icons.Rounded.AccountBalance
    }

/** Cash, card and transfer side by side, always the three of them, and what they add up to. */
@Composable
private fun PaymentTotals(state: StatsUiState) {
    StatsCard(Modifier.fillMaxWidth()) {
        CardTitle("Dinero cobrado")
        InRows(PaymentMethod.entries.size + 1, 210) { index, tile ->
            val method = PaymentMethod.entries.getOrNull(index)
            if (method != null) {
                val paid = state.paidWith(method)
                PaymentTotal(method.icon, method.displayName, paid.revenue, paid.orderCount, tile)
            } else {
                PaymentTotal(
                    Icons.Rounded.Receipt, "Total", state.totalRevenue, state.orderCount, tile, MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

/** Sold, cost and what is left, only with what has a known cost. (spec 27, Req 3.3) */
@Composable
private fun ProfitCard(profit: ProfitSummary) {
    StatsCard(Modifier.fillMaxWidth()) {
        CardTitle("Ganancia real")
        if (!profit.known) {
            Text(
                "Para verla, escribe cuánto te cuesta cada producto en Productos, o cada ingrediente en Inventario. " +
                    "Cuenta desde las ventas que hagas después.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@StatsCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val lost = profit.profit < 0
            val result = if (lost) "Perdiste" else "Ganaste"
            listOf("Vendiste" to profit.sold, "Te costó" to profit.cost, result to abs(profit.profit)).forEach { (label, amount) ->
                Column(Modifier.weight(1f)) {
                    Text(label, fontWeight = FontWeight.SemiBold)
                    Text(
                        StatsFormatters.formatCurrency(amount),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = when {
                            label != result -> MaterialTheme.colorScheme.onSurface
                            lost -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }
        if (profit.withoutCost > 0) {
            Text(
                "Además vendiste ${StatsFormatters.formatCurrency(profit.withoutCost)} de productos sin costo anotado; no se cuentan aquí.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PaymentTotal(
    icon: ImageVector,
    label: String,
    amount: Double,
    orders: Int,
    modifier: Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint)
        Column(Modifier.padding(start = 10.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(StatsFormatters.formatCurrency(amount), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text("$orders pedido(s)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier,
    delta: MetricDelta? = null,
    note: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, tint)
                Text(label, Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
            }
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            if (delta != null && delta.available) DeltaLine(delta)
            if (note != null) {
                Text(note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Arrow plus percentage against the previous period. */
@Composable
private fun DeltaLine(delta: MetricDelta) {
    val tint = when (delta.direction) {
        TrendDirection.UP, TrendDirection.NO_BASELINE -> MaterialTheme.colorScheme.tertiary
        TrendDirection.DOWN -> MaterialTheme.colorScheme.error
        TrendDirection.FLAT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when (delta.direction) {
        TrendDirection.UP, TrendDirection.NO_BASELINE -> Icons.Rounded.ArrowUpward
        TrendDirection.DOWN -> Icons.Rounded.ArrowDownward
        TrendDirection.FLAT -> Icons.Rounded.Remove
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(
            (delta.percent?.let { StatsFormatters.formatPercent(it) } ?: "Nuevo") + " vs antes",
            color = tint,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 2.dp)
        )
    }
}

@Composable
private fun PendingSection(debts: List<Debt>, onCharge: (Debt) -> Unit) {
    StatsCard(Modifier.fillMaxWidth()) {
        CardTitle("Por cobrar")
        debts.forEach { debt ->
            val order = debt.order
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        StatsFormatters.displayCustomerName(order.customerName),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${order.status} · ${StatsFormatters.formatDateTime(order.timestamp)}" +
                            if (debt.paid > 0) " · ya abonó ${StatsFormatters.formatCurrency(debt.paid)}" else "",
                        fontSize = 12.sp,
                        color = PENDING_COLOR
                    )
                }
                Text(
                    StatsFormatters.formatCurrency(debt.owed),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 16.dp)
                )
                Button(onClick = { onCharge(debt) }) { Text("Ya pagó") }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp))
}

/** How many best sellers the card shows; the rest are behind "Ver más". */
private const val TOP_SHOWN = 10

private fun List<ProductSaleSummary>.firstBest() = maxOfOrNull { it.totalQuantity }?.coerceAtLeast(1.0) ?: 1.0

/** Ranked by pieces sold, with a bar comparing each one with the best seller. */
@Composable
private fun TopProducts(products: List<ProductSaleSummary>, best: Double) {
    if (products.isEmpty()) return EmptyNote("Sin datos para este periodo")
    products.forEachIndexed { index, product -> ProductRow(index + 1, product, best) }
}

/** Every product sold in the period, best seller first, in a list that scrolls. */
@Composable
private fun AllProductsDialog(products: List<ProductSaleSummary>, period: String, onDismiss: () -> Unit) {
    val best = products.firstBest()
    AppDialog(onDismiss = onDismiss, wide = 760) {
        DialogHeader(
            icon = Icons.Rounded.ShowChart,
            title = "Lo más vendido",
            subtitle = "$period · ${products.size} producto(s)",
            onClose = onDismiss
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(products, key = { _, it -> it.productName }) { index, product ->
                ProductRow(index + 1, product, best)
            }
        }
    }
}

@Composable
private fun ProductRow(rank: Int, product: ProductSaleSummary, best: Double) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$rank. ${product.productName}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                StatsFormatters.formatQuantitySold(product.totalQuantity),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                StatsFormatters.formatCurrency(product.totalRevenue),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
        LinearProgressIndicator(
            progress = { product.totalQuantity.toFloat() / best.toFloat() },
            modifier = Modifier.fillMaxWidth().height(6.dp)
        )
    }
}

@Composable
private fun RecentOrders(orders: List<OrderEntity>, showDate: Boolean) {
    if (orders.isEmpty()) return EmptyNote("Sin órdenes para este periodo")
    orders.take(10).forEach { OrderRow(it, showDate) }
}

@Composable
private fun OrderRow(order: OrderEntity, showDate: Boolean, showMethod: Boolean = false) {
    val cancelled = order.status == STATUS_CANCELLED
    val owed = isOwed(order.status) || cancelled
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (showDate) {
                StatsFormatters.formatDateTime(order.timestamp)
            } else {
                StatsFormatters.formatOrderTime(order.timestamp)
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            StatsFormatters.displayCustomerName(order.customerName),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
        )
        if (owed || showMethod) {
            Text(
                if (owed) order.status else PaymentMethod.fromStorage(order.paymentMethod).displayName,
                fontSize = 12.sp,
                color = if (cancelled) MaterialTheme.colorScheme.error else if (owed) PENDING_COLOR else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp)
            )
        }
        Text(StatsFormatters.formatCurrency(order.totalAmount), fontWeight = FontWeight.Bold)
    }
}

/** Every order of the period, from newest to oldest or the other way round. */
@Composable
private fun AllOrdersDialog(orders: StateFlow<List<OrderEntity>?>, period: String, onDismiss: () -> Unit) {
    val newestFirst by orders.collectAsStateWithLifecycle()
    var oldestFirst by remember { mutableStateOf(false) }
    val list = newestFirst
    AppDialog(onDismiss = onDismiss, wide = 760) {
        DialogHeader(
            icon = Icons.Rounded.Receipt,
            title = "Todos los pedidos",
            subtitle = if (list == null) period else "$period · ${list.size} pedido(s)",
            onClose = onDismiss
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryChip("↓ Más nuevos primero", !oldestFirst) { oldestFirst = false }
            CategoryChip("↑ Más viejos primero", oldestFirst) { oldestFirst = true }
        }
        when {
            list == null -> EmptyNote("Cargando pedidos…")
            list.isEmpty() -> EmptyNote("Sin órdenes para este periodo")
            // A list of its own for each order, so changing it always starts from the top.
            else -> key(oldestFirst) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(if (oldestFirst) list.asReversed() else list, key = { it.id }) {
                        OrderRow(it, showDate = true, showMethod = true)
                    }
                }
            }
        }
    }
}
