package com.example.puntodeventa.ui.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.CustomizationGroupEntity
import com.example.puntodeventa.data.local.CustomizationOptionEntity
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.ManualDiscount
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.inventory.DialogActions
import com.example.puntodeventa.ui.pos.CartItem
import com.example.puntodeventa.ui.pos.ProductModal
import com.example.puntodeventa.ui.pos.money
import com.example.puntodeventa.ui.pos.typedAmount
import com.example.puntodeventa.ui.stats.StatsFormatters
import com.example.puntodeventa.ui.tickets.ticketNumberOf

private enum class Doing { PAY, ADD, DISCOUNT, CANCEL }

/** One order still owed: its products, its payments and everything that can be done with it. (spec 25, Req 2) */
@Composable
internal fun DebtDetailDialog(
    detail: DebtDetail,
    busy: Boolean,
    viewModel: DebtsViewModel,
    requestCancel: (() -> Unit) -> Unit
) {
    val debt = detail.debt
    val order = debt.order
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
                    Line(line, enabled = !busy, onlyOne = detail.lines.size == 1) {
                        viewModel.setQuantity(order.id, line.item.id, it)
                    }
                }
                OutlinedButton(onClick = { doing = Doing.ADD }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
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
                        "${if (payment.amount < 0) "Le regresaste" else "Abono"} · $method\n${StatsFormatters.formatDateTime(payment.timestamp)}",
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

    val close = { doing = null }
    when (doing) {
        null -> Unit
        Doing.PAY -> PayDialog(debt.owed, close) { method, amount -> viewModel.pay(order.id, method, amount); close() }
        Doing.ADD -> AddProductDialog(viewModel, close) { line, kitchen -> viewModel.addItem(order, line, kitchen); close() }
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
private fun Line(line: DebtLine, enabled: Boolean, onlyOne: Boolean, onQuantity: (Int) -> Unit) {
    val item = line.item
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.productName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val detail = (line.extras + listOfNotNull(item.extraNotes?.let { "Nota: $it" })).joinToString(" · ")
            if (detail.isNotEmpty()) Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(item.totalPrice), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
        }
        val last = item.quantity == 1
        IconButton(onClick = { onQuantity(item.quantity - 1) }, enabled = enabled && !(last && onlyOne)) {
            if (last) Icon(Icons.Rounded.DeleteOutline, "Quitar ${item.productName}", tint = MaterialTheme.colorScheme.error)
            else Icon(Icons.Rounded.Remove, "Uno menos de ${item.productName}")
        }
        Text("${item.quantity}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = { onQuantity(item.quantity + 1) }, enabled = enabled && item.quantity < 99) {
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

/** One payment, whole or a part; more cash than what is owed gives change. (Req 2.3) */
@Composable
private fun PayDialog(owed: Double, onDismiss: () -> Unit, onPay: (PaymentMethod, Double) -> Unit) {
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var text by remember { mutableStateOf("") }
    val typed = typedAmount(text)
    val over = typed?.let { cents(it - owed) } ?: 0.0
    val valid = typed != null && (over <= 0 || method == PaymentMethod.CASH)
    AppDialog(onDismiss = onDismiss, wide = 540) {
        DialogHeader(Icons.Rounded.Payments, "¿Cuánto te dio?", "Le faltan ${money(owed)}", onDismiss)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMethod.entries.forEach { FilterChip(it == method, { method = it }, { Text(it.displayName) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MoneyField("Cantidad", text, Modifier.weight(1f)) { text = it }
            OutlinedButton(onClick = { text = owed.toBigDecimal().toPlainString().removeSuffix(".0") }) { Text("Todo") }
        }
        Text(
            when {
                typed == null -> "Escribe lo que te dio, aunque sea una parte"
                over > 0 && method == PaymentMethod.CASH -> "Queda pagado. Dale ${money(over)} de cambio"
                over > 0 -> "Es más de lo que debe"
                over == 0.0 -> "Queda pagado"
                else -> "Le faltarán ${money(-over)}"
            },
            fontWeight = FontWeight.SemiBold
        )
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

/** Finds a product of any menu and opens the usual window to choose its options. (Req 2.4) */
@Composable
private fun AddProductDialog(viewModel: DebtsViewModel, onDismiss: () -> Unit, onAdd: (CartItem, Boolean) -> Unit) {
    val products by remember { viewModel.catalog }.collectAsStateWithLifecycle(emptyList())
    var search by remember { mutableStateOf("") }
    var kitchen by remember { mutableStateOf(viewModel.tellsKitchen) }
    var chosen by remember { mutableStateOf<Product?>(null) }
    var options by remember {
        mutableStateOf<Pair<List<CustomizationGroupEntity>, Map<String, List<CustomizationOptionEntity>>>?>(null)
    }
    LaunchedEffect(chosen) { options = chosen?.let { viewModel.optionsOf(it.id) } }

    AppDialog(onDismiss = onDismiss, wide = 640) {
        DialogHeader(Icons.Rounded.Add, "¿Qué más pidió?", "Se suma a lo que debe", onDismiss)
        OutlinedTextField(search, { search = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Buscar producto") }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Avisar a cocina (imprime solo lo nuevo)", Modifier.weight(1f))
            Switch(kitchen, { kitchen = it })
        }
        LazyColumn(Modifier.heightIn(max = 380.dp).weight(1f, fill = false)) {
            items(products.filter { it.name.contains(search.trim(), ignoreCase = true) }, key = { it.id }) { product ->
                TextButton(onClick = { chosen = product }, modifier = Modifier.fillMaxWidth()) {
                    Text("${product.emoji} ${product.name}", Modifier.weight(1f), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(money(product.basePrice), Modifier.width(90.dp), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    val product = chosen
    val loaded = options
    if (product != null && loaded != null) {
        ProductModal(
            product = product,
            customizationGroups = loaded.first,
            customizationOptions = loaded.second,
            onAddToCart = {
                if (chosen != null) onAdd(it, kitchen)
                chosen = null
            },
            onDismiss = { chosen = null }
        )
    }
}
