package com.example.puntodeventa.ui.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.ManualDiscount
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.inventory.DialogActions
import com.example.puntodeventa.ui.pos.canTakeOne
import com.example.puntodeventa.ui.pos.money
import com.example.puntodeventa.data.local.OrderItemEntity
import com.example.puntodeventa.data.model.MAX_QUANTITY_SOLD
import com.example.puntodeventa.data.model.quantityLabel
import com.example.puntodeventa.data.model.isSaidExactly
import androidx.compose.material3.FilledTonalButton
import com.example.puntodeventa.ui.pos.typedAmount
import com.example.puntodeventa.ui.pos.BILLS
import com.example.puntodeventa.ui.pos.Bill
import com.example.puntodeventa.ui.pos.COINS
import com.example.puntodeventa.ui.pos.ChangePicture
import com.example.puntodeventa.ui.pos.Coin
import com.example.puntodeventa.ui.pos.ReceivedPieces
import com.example.puntodeventa.ui.stats.StatsFormatters
import com.example.puntodeventa.ui.tickets.ticketNumberOf

private enum class Doing { PAY, DISCOUNT, CANCEL }

/** One order still owed: its products, its payments and everything that can be done with it. (spec 25, Req 2) */
@Composable
internal fun DebtDetailDialog(
    detail: DebtDetail,
    busy: Boolean,
    viewModel: DebtsViewModel,
    requestCancel: (() -> Unit) -> Unit,
    onAdd: () -> Unit
) {
    val debt = detail.debt
    val order = debt.order
    var settling by remember { mutableStateOf<OrderItemEntity?>(null) }
    var doing by remember { mutableStateOf<Doing?>(null) }
    AppDialog(onDismiss = { viewModel.open(null) }, wide = 980) {
        DialogHeader(
            icon = Icons.Rounded.Receipt,
            title = "${StatsFormatters.displayCustomerName(order.customerName)} ${ticketNumberOf(order)?.let { "#$it" }.orEmpty()}",
            subtitle = "${DebtsViewModel.ageOf(order.timestamp)} · ${StatsFormatters.formatDateTime(order.timestamp)}",
            onClose = { viewModel.open(null) }
        )
        Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1.3f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Lo que pidió", fontWeight = FontWeight.Bold)
                detail.lines.forEach { line ->
                    Line(
                        line, debt.owed, enabled = !busy, onlyOne = detail.lines.size == 1,
                        onSettle = { settling = line.item }
                    ) { viewModel.setQuantity(order.id, line.item.id, it) }
                }
                OutlinedButton(onClick = onAdd, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Agregar algo más", Modifier.padding(start = 8.dp))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (order.discount > 0) Amount(order.discountNote ?: "Descuento", "-${money(order.discount)}")
                Amount("Total del pedido", money(order.totalAmount))
                detail.payments.forEach { payment ->
                    val method = PaymentMethod.fromStorage(payment.method).displayName
                    Amount(
                        "${if (payment.amount < 0) "Le regresaste" else payment.concept?.let { "Pagó $it" } ?: "Abono"} · $method\n${StatsFormatters.formatDateTime(payment.timestamp)}",
                        money(payment.amount)
                    )
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Le falta", Modifier.weight(1f), fontSize = 18.sp)
                    Text(money(debt.owed), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = { doing = Doing.PAY }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(60.dp)) {
                    Icon(Icons.Rounded.Payments, contentDescription = null)
                    Text("Anotar pago", Modifier.padding(start = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { requestCancel { doing = Doing.DISCOUNT } }, enabled = !busy, modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Percent, contentDescription = null)
                        Text("Descuento", Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.print(order) }, enabled = !busy, modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null)
                        Text("Imprimir", Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                }
                TextButton(onClick = { requestCancel { doing = Doing.CANCEL } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Cancel, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text("Cancelar la venta", Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    // (spec 30, Req 2.1)
    settling?.let { item ->
        PayDialog(
            owed = item.owed(debt.owed),
            onDismiss = { settling = null },
            title = "Liquidar ${item.productName}",
            startsFull = true
        ) { method, amount ->
            viewModel.payItem(order.id, item, method, amount)
            settling = null
        }
    }

    val close = { doing = null }
    when (doing) {
        null -> Unit
        Doing.PAY -> PayDialog(debt.owed, close) { method, amount -> viewModel.pay(order.id, method, amount); close() }
        Doing.DISCOUNT -> DiscountDialog(order.totalAmount, order.discount > 0, close) {
            // On top of what it already had, so a discount never makes the total go up.
            viewModel.addDiscount(order.id, it?.of(order.totalAmount))
            close()
        }
        Doing.CANCEL -> CancelSaleDialog(order, debt.paid, close) { viewModel.cancel(order.id, it); close() }
    }
}

@Composable
private fun Amount(label: String, amount: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Text(amount, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Line(
    line: DebtLine,
    orderOwed: Double,
    enabled: Boolean,
    onlyOne: Boolean,
    onSettle: () -> Unit,
    onQuantity: (Double) -> Unit
) {
    val item = line.item
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.productName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // (spec 33, Req 2.2)
            line.given?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val detail = (line.extras + listOfNotNull(item.extraNotes?.let { "Nota: $it" })).joinToString(" · ")
            if (detail.isNotEmpty()) Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(cents(item.totalPrice - item.discount)), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
            val owed = item.owed(orderOwed)
            if (item.paid > 0 && owed > 0) Text("Ya pagó ${money(item.paid)} de este", fontSize = 13.sp)
            if (owed > 0) {
                FilledTonalButton(onClick = onSettle, enabled = enabled, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Text("Liquidar ${money(owed)}")
                }
            } else {
                Text("✓ Liquidado", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        // One trip more or less makes no sense for what was measured. (spec 33, Req 2.2)
        val measured = line.given != null && !isSaidExactly(item.quantity)
        val last = measured || !canTakeOne(item.quantity)
        IconButton(onClick = { onQuantity(if (last) 0.0 else item.quantity - 1) }, enabled = enabled && !(last && onlyOne)) {
            if (last) Icon(Icons.Rounded.DeleteOutline, "Quitar ${item.productName}", tint = MaterialTheme.colorScheme.error)
            else Icon(Icons.Rounded.Remove, "Uno menos de ${item.productName}")
        }
        if (!measured) Text(quantityLabel(item.quantity), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (!measured) IconButton(onClick = { onQuantity(item.quantity + 1) }, enabled = enabled && item.quantity < MAX_QUANTITY_SOLD) {
            Icon(Icons.Rounded.Add, "Uno más de ${item.productName}")
        }
    }
}

@Composable
internal fun MoneyField(label: String, text: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = { if (it.length <= 9) onChange(it) },
        label = { Text(label) },
        prefix = { Text("$ ") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

/** One payment, whole or a part; more cash than what is owed gives change. (Req 2.3; bills: spec 34, Req 1) */
@Composable
private fun PayDialog(
    owed: Double,
    onDismiss: () -> Unit,
    title: String = "¿Cuánto te dio?",
    startsFull: Boolean = false,
    onPay: (PaymentMethod, Double) -> Unit
) {
    val whole = owed.toBigDecimal().toPlainString().removeSuffix(".0")
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var text by remember { mutableStateOf(if (startsFull) whole else "") }
    // The bills tapped; empty while the amount is written by hand.
    var pieces by remember { mutableStateOf(emptyMap<Int, Int>()) }
    fun change(value: Int, by: Int) {
        val counts = pieces + (value to (pieces[value] ?: 0) + by)
        val sum = counts.entries.sumOf { it.key * it.value }
        if (sum > 999_999) return
        pieces = counts.filterValues { it > 0 }
        text = if (sum == 0) "" else "$sum"
    }
    fun write(value: String) {
        text = value
        pieces = emptyMap()
    }
    val typed = typedAmount(text)
    val over = typed?.let { cents(it - owed) } ?: 0.0
    val cash = method == PaymentMethod.CASH
    val valid = typed != null && (over <= 0 || cash)
    AppDialog(onDismiss = onDismiss, wide = if (cash) 980 else 540, dismissOnOutside = pieces.isEmpty()) {
        DialogHeader(Icons.Rounded.Payments, title, "Le faltan ${money(owed)}", onDismiss)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMethod.entries.forEach { option ->
                FilterChip(option == method, {
                    // Bills only mean something in cash.
                    if (option != PaymentMethod.CASH && pieces.isNotEmpty()) write("")
                    method = option
                }, { Text(option.displayName) })
            }
        }
        Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (cash) {
                Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Toca lo que te dio")
                    BILLS.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { value -> Bill(value, pieces[value] ?: 0, Modifier.weight(1f)) { change(value, 1) } }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        COINS.forEach { value -> Coin(value, pieces[value] ?: 0) { change(value, 1) } }
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField("Cantidad", text, Modifier.weight(1f)) { write(it) }
                    OutlinedButton(onClick = { write(whole) }) { Text("Todo") }
                }
                ReceivedPieces(pieces, MaterialTheme.colorScheme.onSurface) { change(it, -1) }
                Text(
                    when {
                        typed == null -> if (cash) "Toca los billetes o escribe lo que te dio, aunque sea una parte" else "Escribe lo que te dio, aunque sea una parte"
                        over > 0 && cash -> "Queda pagado. Dale ${money(over)} de cambio"
                        over > 0 -> "Es más de lo que debe"
                        over == 0.0 -> "Queda pagado"
                        else -> "Le faltarán ${money(-over)}"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (cash && over > 0) ChangePicture(over)
            }
        }
        DialogActions("Guardar pago", valid, onDismiss) { onPay(method, minOf(typed!!, owed)) }
    }
}

/** A percentage or pesos off; also used at checkout. (spec 26, Req 1.5) */
@Composable
internal fun DiscountDialog(total: Double, hasOne: Boolean, onDismiss: () -> Unit, onSave: (ManualDiscount?) -> Unit) {
    var percent by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    val discount = typedAmount(text)?.takeIf { !percent || it <= 100 }?.let { ManualDiscount(it, percent) }
    AppDialog(onDismiss = onDismiss, wide = 540) {
        DialogHeader(Icons.Rounded.Percent, "Hacer un descuento", "Sobre ${money(total)}", onDismiss)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(percent, { percent = true }, { Text("Porcentaje %") })
            FilterChip(!percent, { percent = false }, { Text("Pesos $") })
        }
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= 9) text = it },
            label = { Text(if (percent) "¿Qué porcentaje? (1 a 100)" else "¿Cuántos pesos menos?") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        if (discount != null) {
            val off = discount.of(total)
            Text("Son ${money(off)} menos: queda en ${money(cents(total - off))}", fontWeight = FontWeight.SemiBold)
        }
        if (hasOne) TextButton(onClick = { onSave(null) }) { Text("Quitar el descuento que tiene") }
        DialogActions("Aplicar", discount != null, onDismiss) { onSave(discount) }
    }
}

private val REASONS = listOf("Se cobró por error", "El cliente ya no lo quiso", "Producto equivocado", "No había")

/** Asks why; the sale is not erased. (spec 25, Req 3.1) */
@Composable
internal fun CancelSaleDialog(order: OrderEntity, paid: Double, onDismiss: () -> Unit, onCancel: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    AppDialog(onDismiss = onDismiss, wide = 560) {
        DialogHeader(
            Icons.Rounded.Cancel,
            "¿Cancelar la venta ${ticketNumberOf(order)?.let { "#$it" }.orEmpty()}?",
            "${StatsFormatters.displayCustomerName(order.customerName)} · ${money(order.totalAmount)}",
            onDismiss
        )
        Text("Deja de contar en Estadísticas y lo vendido regresa al inventario. Queda anotada como cancelada y no se puede deshacer.")
        if (paid > 0) Text("Regrésale ${money(cents(paid))} al cliente.", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
        REASONS.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { FilterChip(reason == it, { reason = it }, { Text(it) }) }
            }
        }
        OutlinedTextField(
            reason, { reason = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("¿Por qué se cancela?") }, singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(56.dp)) { Text("No cancelar") }
            Button(
                onClick = { onCancel(reason) },
                enabled = reason.isNotBlank(),
                colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
                modifier = Modifier.weight(1f).height(56.dp)
            ) { Text("Sí, cancelar venta") }
        }
    }
}
