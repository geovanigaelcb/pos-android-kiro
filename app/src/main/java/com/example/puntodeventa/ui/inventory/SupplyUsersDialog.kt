package com.example.puntodeventa.ui.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.compatibleWith
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.repository.ProductStock
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.EmojiText
import com.example.puntodeventa.ui.pos.CategoryChip

/** What each product spends of a supply, as it is being typed. */
internal class SupplyUsers(private val supplyId: String, private val counted: StockUnit, products: List<ProductStock>) {

    private val before: Map<String, Double> = products.mapNotNull { product ->
        product.inventory.uses.firstOrNull { it.supplyId == supplyId }?.amount?.let { product.id to it }
    }.toMap()

    fun start(unit: StockUnit): Map<String, String> = before.mapValues { (_, amount) -> shown(amount, unit) }

    private fun shown(amount: Double, unit: StockUnit) = quantityText(counted.convert(amount, unit) ?: amount)

    /** Only what is different from before, in the unit of the supply; null takes it out. (Req 1.4) */
    fun changes(texts: Map<String, String>, unit: StockUnit): Map<String, Double?> {
        val removed = before.keys.filter { it !in texts }.associateWith { null as Double? }
        val written = texts.filter { (id, text) -> before[id]?.let { shown(it, unit) } != text }
            .mapValues { (_, text) -> amountOf(text)?.let { unit.convert(it, counted) } }
        return removed + written
    }

    companion object {
        fun amountOf(text: String): Double? = parseQuantity(text)?.takeIf { it > 0 }
    }
}

/** Marks every product that spends one supply: all the tortas use one bolillo. (spec 32, Req 1) */
@Composable
internal fun SupplyUsersDialog(
    supplyId: String,
    name: String,
    counted: StockUnit,
    units: List<StockUnit>,
    products: List<ProductStock>,
    onDismiss: () -> Unit,
    onSave: (Map<String, Double?>) -> Unit
) {
    // What was there when it was opened: a sale meanwhile must not undo what is being typed.
    val users = remember { SupplyUsers(supplyId, counted, products) }
    var unit by remember { mutableStateOf(counted.small) }
    var texts by remember { mutableStateOf(users.start(unit)) }
    var each by remember { mutableStateOf(if (counted.small == counted) "1" else "") }
    var category by remember { mutableStateOf<String?>(null) }

    val categories = remember(products) { products.map { it.category }.filter { it.isNotBlank() }.distinct() }
    val visible = products.filter { category == null || it.category == category }
    val free = visible.filter { it.inventory.mode != StockMode.PRODUCT }
    val allMarked = free.isNotEmpty() && free.all { it.id in texts }
    val valid = texts.values.all { SupplyUsers.amountOf(it) != null }

    AppDialog(onDismiss = onDismiss, wide = 760, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.Inventory2, "¿Qué productos gastan $name?", "Márcalos: todos descuentan del mismo", onDismiss)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuantityField("Cada venta gasta", each, Modifier.weight(1f)) { typed ->
                // Those marked with the usual amount follow it; one with its own keeps it. (Req 1.2)
                texts = texts.mapValues { (_, text) -> if (text == each) typed else text }
                each = typed
            }
            UnitMenu(unit, units.compatibleWith(counted)) { chosen ->
                fun inChosen(text: String) =
                    parseQuantity(text)?.let { unit.convert(it, chosen) }?.let(::quantityText) ?: text
                texts = texts.mapValues { inChosen(it.value) }
                each = inChosen(each)
                unit = chosen
            }
        }
        if (categories.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryChip("Todos", category == null) { category = null }
                categories.forEach { option -> CategoryChip(option, category == option) { category = option } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${texts.size} marcado(s)", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            TextButton(enabled = free.isNotEmpty(), onClick = {
                val ids = free.map { it.id }
                texts = if (allMarked) texts - ids.toSet() else ids.filter { it !in texts }.associateWith { each } + texts
            }) { Text(if (allMarked) "Quitar estos" else "Marcar todos estos") }
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(visible, key = { it.id }) { product ->
                val text = texts[product.id]
                val ownCount = product.inventory.mode == StockMode.PRODUCT
                val toggle = { texts = if (text == null) texts + (product.id to each) else texts - product.id }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = !ownCount, onClick = toggle),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(text != null, { toggle() }, enabled = !ownCount)
                    Column(Modifier.weight(1f)) {
                        EmojiText(
                            "${product.emoji} ${product.name}".trim(),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        // (Req 1.5)
                        if (ownCount) Hint("Ya se cuenta solo. Para usarlo aquí, borra primero su inventario en Productos.")
                    }
                    if (text != null) {
                        QuantityField("Gasta (${unit.short})", text, Modifier.width(150.dp)) { texts = texts + (product.id to it) }
                    }
                }
            }
        }
        if (!valid) Text("Escribe cuánto gasta cada uno de los marcados", color = MaterialTheme.colorScheme.error)
        DialogActions("Guardar", valid, onDismiss) { onSave(users.changes(texts, unit)) }
    }
}
