package com.example.puntodeventa.ui.debts

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.Debt
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.ui.common.ScreenHeader
import com.example.puntodeventa.ui.pos.AddingTo
import com.example.puntodeventa.ui.pos.CategoryChip
import com.example.puntodeventa.ui.pos.money
import com.example.puntodeventa.ui.stats.StatsFormatters
import com.example.puntodeventa.ui.tickets.ticketNumberOf
import java.time.LocalDate
import java.time.ZoneId

/** Who owes, how much, and how much has come in. (spec 25, Req 2) */
@Composable
fun DebtsScreen(
    viewModel: DebtsViewModel,
    requestCancel: (() -> Unit) -> Unit,
    /** The sales screen, used to add products to an order. (spec 30, Req 3) */
    addProducts: @Composable (AddingTo) -> Unit
) {
    val all by viewModel.debts.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearMessage()
        }
    }

    var adding by rememberSaveable { mutableStateOf(false) }
    var kitchen by remember { mutableStateOf(viewModel.tellsKitchen) }
    val target = detail
    // Also when the order was paid or cancelled meanwhile.
    LaunchedEffect(target == null) { if (target == null) adding = false }
    if (adding && target != null) {
        val order = target.debt.order
        addProducts(
            AddingTo(
                customer = "${StatsFormatters.displayCustomerName(order.customerName)} ${ticketNumberOf(order)?.let { "#$it" }.orEmpty()}",
                owed = target.debt.owed,
                tellKitchen = kitchen,
                onTellKitchen = { kitchen = it },
                busy = busy,
                onDone = { lines -> viewModel.addItems(order, lines, kitchen) { adding = false } },
                onClose = { adding = false }
            )
        )
        return
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Por cobrar", "Quién te debe, cuánto ha pagado y cuánto le falta")
        val debts = all ?: return@Column
        val shown = remember(debts, filter) { filterDebts(debts, filter, LocalDate.now(), ZoneId.systemDefault()) }
        Row(
            Modifier.fillMaxWidth().padding(16.dp, 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val ink = MaterialTheme.colorScheme.onBackground
            OutlinedTextField(
                value = filter.search,
                onValueChange = { viewModel.setFilter(filter.copy(search = it.take(40))) },
                label = { Text("Buscar por nombre o número") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ink, unfocusedTextColor = ink, focusedLabelColor = ink, unfocusedLabelColor = ink,
                    focusedLeadingIconColor = ink, unfocusedLeadingIconColor = ink
                ),
                modifier = Modifier.weight(1f)
            )
            Column(horizontalAlignment = Alignment.End) {
                Text("${shown.size} pedido(s) · te deben", color = ink)
                Text(money(cents(shown.sumOf { it.owed })), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = ink)
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DebtAge.entries.forEach { age ->
                CategoryChip(age.label, filter.age == age) { viewModel.setFilter(filter.copy(age = age)) }
            }
            Choice(filter.paid.label, filter.paid != DebtPaid.ALL, DebtPaid.entries, { it.label }) {
                viewModel.setFilter(filter.copy(paid = it))
            }
            Choice("Orden: ${filter.sort.label}", false, DebtSort.entries, { it.label }) {
                viewModel.setFilter(filter.copy(sort = it))
            }
        }
        if (shown.isEmpty()) {
            Text(
                if (debts.isEmpty()) "Nadie te debe. Los pedidos sin pagar o con abono aparecen aquí."
                else "Nada con esos filtros",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth().padding(top = 80.dp)
            )
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(330.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(shown, key = { it.order.id }) { debt -> DebtCard(debt) { viewModel.open(debt.order.id) } }
        }
    }

    detail?.let { DebtDetailDialog(it, busy, viewModel, requestCancel) { adding = true } }
}

@Composable
private fun <T> Choice(label: String, active: Boolean, options: List<T>, name: (T) -> String, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        CategoryChip("$label ▾", active) { open = true }
        DropdownMenu(open, { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(name(option)) }, onClick = {
                    onChoose(option)
                    open = false
                })
            }
        }
    }
}

@Composable
private fun DebtCard(debt: Debt, onOpen: () -> Unit) {
    val order = debt.order
    Surface(onClick = onOpen, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    StatsFormatters.displayCustomerName(order.customerName),
                    fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ticketNumberOf(order)?.let { Text("#$it", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            }
            Text(
                "${DebtsViewModel.ageOf(order.timestamp)} · ${StatsFormatters.formatDateTime(order.timestamp)}",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Le falta", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money(debt.owed), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = onOpen) { Text("Abrir") }
            }
            LinearProgressIndicator(
                progress = { if (order.totalAmount > 0) (debt.paid / order.totalAmount).toFloat().coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth()
            )
            Text("Pagó ${money(cents(debt.paid))} de ${money(order.totalAmount)}", fontSize = 13.sp)
        }
    }
}
