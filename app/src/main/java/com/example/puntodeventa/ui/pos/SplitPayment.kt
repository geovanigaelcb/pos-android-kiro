package com.example.puntodeventa.ui.pos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.data.model.settle
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.debts.MoneyField
import com.example.puntodeventa.ui.inventory.DialogActions

/** How much came with each method; less than the total leaves the rest owed. (spec 25, Req 1.1, 1.2) */
@Composable
internal fun SplitDialog(
    total: Double,
    current: Map<PaymentMethod, Double>,
    onDismiss: () -> Unit,
    onSave: (Map<PaymentMethod, Double>) -> Unit
) {
    val texts = remember {
        mutableStateMapOf<PaymentMethod, String>().apply { current.forEach { (method, amount) -> put(method, plain(amount)) } }
    }
    val parts = PaymentMethod.entries.associateWith { typedAmount(texts[it].orEmpty()) ?: 0.0 }
    val badText = texts.values.any { it.isNotBlank() && typedAmount(it) == null && it.trim().toDoubleOrNull() != 0.0 }
    val settled = settle(total, parts)
    AppDialog(onDismiss = onDismiss, wide = 560, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.Payments, "Dividir el pago o dejar un abono", "Total: ${money(total)}", onDismiss)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PaymentMethod.entries.forEach { method ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField(method.displayName, texts[method].orEmpty(), Modifier.weight(1f)) { texts[method] = it }
                    val rest = cents(total - (parts.values.sum() - parts.getValue(method)))
                    OutlinedButton(onClick = { texts[method] = plain(rest) }, enabled = rest > 0) { Text("Lo que falta") }
                }
            }
        }
        Text(
            when {
                badText -> "Revisa las cantidades"
                parts.values.sum() <= 0 -> "Escribe cuánto te dio con cada uno"
                !settled.valid -> "Es más que el total, y solo el efectivo da cambio"
                settled.owed > 0 -> "Le faltarán ${money(settled.owed)}. El pedido quedará en «Por cobrar»"
                settled.change > 0 -> "Queda pagado. Cambio: ${money(settled.change)}"
                else -> "Queda pagado"
            },
            fontWeight = FontWeight.SemiBold
        )
        DialogActions("Usar estas cantidades", settled.valid && !badText, onDismiss) { onSave(parts) }
    }
}

private fun plain(amount: Double) = amount.toBigDecimal().toPlainString().removeSuffix(".0")

/** What was agreed, in the place of the bills. */
@Composable
internal fun SplitSummary(
    total: Double,
    parts: Map<PaymentMethod, Double>,
    hasName: Boolean,
    onChange: () -> Unit,
    onRemove: () -> Unit
) {
    val settled = settle(total, parts)
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pago dividido", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            parts.forEach { (method, amount) -> Amount(method.displayName, amount) }
            if (settled.change > 0) Amount("Cambio", settled.change)
            if (settled.owed > 0) Amount("Le falta pagar", settled.owed)
            if (!settled.valid) Text("Las cantidades ya no cuadran con el total. Cámbialas.", color = MaterialTheme.colorScheme.error)
            if (settled.owed > 0 && !hasName) {
                Text(
                    "Escribe arriba el nombre del cliente para saber quién debe",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onChange, modifier = Modifier.weight(1f)) { Text("Cambiar cantidades") }
                OutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f)) { Text("Pago normal") }
            }
        }
    }
}

@Composable
private fun Amount(label: String, amount: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Text(money(amount), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}
