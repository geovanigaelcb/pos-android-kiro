package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import com.example.puntodeventa.data.model.MAX_QUANTITY_SOLD
import androidx.compose.material3.FilterChip
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.data.model.compatibleWith
import com.example.puntodeventa.data.model.parseMeasure
import com.example.puntodeventa.data.model.parseParts
import com.example.puntodeventa.ui.inventory.UnitMenu
import com.example.puntodeventa.data.model.quantityLabel
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.puntodeventa.data.local.CustomizationGroupEntity
import com.example.puntodeventa.data.local.CustomizationOptionEntity
import com.example.puntodeventa.data.model.MAX_RENT_TIMES
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.model.RentPer
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.model.shortDate
import com.example.puntodeventa.ui.debts.MoneyField
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.MaterialTheme
import java.util.UUID

/**
 * Product detail modal for configuring and adding a product to the cart.
 *
 * Left side displays product emoji, name, and base price.
 * Right side displays customization groups (checkboxes or radio buttons).
 * Bottom section has extra notes field, quantity selector, and action buttons.
 *
 * @param product The product being configured
 * @param customizationGroups List of customization groups for this product
 * @param customizationOptions Map of groupId to list of options for that group
 * @param onAddToCart Callback invoked with the built CartItem when "Agregar"/"Actualizar" is pressed
 * @param onDismiss Callback invoked when "Cancelar" is pressed or modal is dismissed
 * @param editingCartItem When non-null, the modal operates in edit mode pre-filled with this item's data
 */
@Composable
fun ProductModal(
    product: Product,
    customizationGroups: List<CustomizationGroupEntity>,
    customizationOptions: Map<String, List<CustomizationOptionEntity>>,
    onAddToCart: (CartItem) -> Unit,
    onDismiss: () -> Unit,
    editingCartItem: CartItem? = null,
    quickNotes: List<String> = emptyList(),
    /** What one of it is, when it is known. (spec 31, Req 1.3) */
    gives: Gives? = null,
    units: List<StockUnit> = StockUnit.entries,
    /** Asks for the password if needed and then lets the price be written; null when it is off. (spec 34, Req 4) */
    askPrice: ((() -> Unit) -> Unit)? = null
) {
    val isEditMode = editingCartItem != null

    // ── Internal state ───────────────────────────────────────────────────────
    var quantity by remember { mutableDoubleStateOf(editingCartItem?.quantity ?: 1.0) }
    // Any other part, written by hand; empty while the buttons are used. (spec 30, Req 1.2)
    var typedQuantity by remember { mutableStateOf("") }
    fun choose(value: Double) {
        quantity = value
        typedQuantity = ""
    }
    // Meters, kilos… instead of parts of a whole one. (spec 33, Req 1)
    val measurable = gives?.takeIf { product.sellsParts && it.canBeMeasured }
    var byMeasure by remember { mutableStateOf(true) }
    var typedIn by remember { mutableStateOf(gives?.unit ?: StockUnit.PIECE) }
    val measured = measurable?.takeIf { byMeasure }
    fun quantityOf(text: String): Double? =
        if (measured == null) parseParts(text) else parseMeasure(text)?.let { measured.quantityFor(it, typedIn) }
    val quantityFits = typedQuantity.isBlank() || quantityOf(typedQuantity) != null
    val amount = measured?.amountIn(quantity, typedIn) ?: quantity
    /** [value] in what is being written now: meters, or products. */
    fun chooseAmount(value: Double) {
        if (measured == null) choose(value) else measured.quantityFor(value, typedIn)?.let(::choose)
    }
    fun said(value: Double) = if (measured == null) quantityLabel(value) else "${quantityLabel(value)} ${typedIn.short}"
    // Null while the price is the one of the product. (spec 34, Req 4.2)
    var priceText by remember { mutableStateOf(editingCartItem?.ownPrice?.let(::quantityText)) }
    val ownPrice = priceText?.let(::typedAmount)
    val rate = ownPrice ?: product.basePrice
    // (spec 34, Req 3.2)
    var rentTimes by remember { mutableIntStateOf(editingCartItem?.rentTimes ?: 1) }
    val basePrice = if (product.rentPer == null) rate else cents(rate * rentTimes)
    var extraNotes by remember { mutableStateOf(editingCartItem?.extraNotes ?: "") }

    // For "multiple_checkboxes": track selected option IDs per group
    val checkboxSelections = remember(customizationGroups, customizationOptions) {
        mutableStateMapOf<String, Boolean>().apply {
            if (editingCartItem != null) {
                val selectedOptionIds = editingCartItem.selectedCustomizations.map { it.optionId }.toSet()
                customizationGroups.filter { it.selectionType == "multiple_checkboxes" }.forEach { group ->
                    customizationOptions[group.id].orEmpty().forEach { option ->
                        if (option.id in selectedOptionIds) {
                            put(option.id, true)
                        }
                    }
                }
            }
        }
    }

    // For "single_option": track selected option ID per group
    val radioSelections = remember(customizationGroups, customizationOptions) {
        mutableStateMapOf<String, String>().apply {
            if (editingCartItem != null) {
                val selectedOptionIds = editingCartItem.selectedCustomizations.map { it.optionId }.toSet()
                customizationGroups.filter { it.selectionType == "single_option" }.forEach { group ->
                    customizationOptions[group.id].orEmpty().forEach { option ->
                        if (option.id in selectedOptionIds) {
                            put(group.id, option.id)
                        }
                    }
                }
            }
        }
    }

    val selected = buildSelectedCustomizations(
        customizationGroups = customizationGroups,
        customizationOptions = customizationOptions,
        checkboxSelections = checkboxSelections,
        radioSelections = radioSelections
    )
    val totalPrice = calculateItemTotal(basePrice, selected.map { it.extraPrice }, quantity)

    // A tall, narrow sheet: options go top to bottom and the quantity stays always in reach.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.width(520.dp).padding(vertical = 12.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    EmojiText(text = product.emoji, fontSize = 48.sp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = product.name,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${money(rate)} ${if (product.rentPer != null) "por ${product.rentPer.one}" else if (gives != null) "por ${gives.text()}" else if (product.sellsParts) "completo" else "por pieza"}",
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (gives != null && quantityFits) {
                            Text(
                                "Estás dando ${gives.text(quantity)}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                if (askPrice != null || priceText != null) {
                    if (priceText == null) {
                        TextButton(onClick = { askPrice?.invoke { priceText = "" } }) { Text("Cambiar el precio", fontSize = 16.sp) }
                    } else Row(
                        Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MoneyField("Precio solo para esta venta", priceText.orEmpty(), Modifier.weight(1f)) { priceText = it }
                        TextButton(onClick = { priceText = null }) { Text("El de siempre") }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    customizationGroups.forEach { group ->
                        SectionTitle(group.groupName)
                        val single = group.selectionType == "single_option"
                        customizationOptions[group.id].orEmpty().chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { option ->
                                    val isSelected =
                                        if (single) radioSelections[group.id] == option.id
                                        else checkboxSelections[option.id] == true
                                    ChoiceRow(
                                        label = option.optionName,
                                        price = if (option.extraPrice > 0) "+${money(option.extraPrice)}" else "",
                                        selected = isSelected,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (single) radioSelections[group.id] = option.id
                                            else checkboxSelections[option.id] = !isSelected
                                        }
                                    )
                                }
                                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    if (quickNotes.isNotEmpty()) SectionTitle("Notas rápidas")
                    quickNotes.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { note ->
                                val active = note in noteParts(extraNotes)
                                ChoiceRow(note, "", active, Modifier.weight(1f)) {
                                    val parts = noteParts(extraNotes)
                                    extraNotes = (if (active) parts - note else parts + note)
                                        .joinToString(", ").take(200)
                                }
                            }
                            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    OutlinedTextField(
                        value = extraNotes,
                        onValueChange = { if (it.length <= 200) extraNotes = it },
                        label = { Text("Comentario extra") },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        maxLines = 2
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                product.rentPer?.let { per -> RentTime(per, rentTimes) { rentTimes = it } }
                // First of all, because the buttons are only shortcuts. (spec 30, Req 1.2)
                if (measurable != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(byMeasure, { byMeasure = true; typedQuantity = "" }, { Text("Por medida", fontSize = 16.sp) })
                        FilterChip(!byMeasure, { byMeasure = false; typedQuantity = "" }, { Text("Por partes", fontSize = 16.sp) })
                        Spacer(Modifier.weight(1f))
                        if (byMeasure) UnitMenu(typedIn, units.compatibleWith(measurable.unit)) { unit ->
                            typedIn = unit
                            // What is written stays as it is, now in the new unit: 500, but kilos. (Req 1.2)
                            parseMeasure(typedQuantity)?.let { measurable.quantityFor(it, unit) }?.let { quantity = it }
                        }
                    }
                }
                if (product.sellsParts) {
                    OutlinedTextField(
                        value = typedQuantity,
                        onValueChange = { text ->
                            typedQuantity = text.take(11)
                            quantityOf(typedQuantity)?.let { quantity = it }
                        },
                        label = {
                            Text(if (measured == null) "Escribe tú cuánto le das" else "¿Cuánto le das? En ${typedIn.label.lowercase()}")
                        },
                        placeholder = { Text(if (measured == null) "0.10, 1/8, 2.5…" else "12.213, 0.5, 1/2…") },
                        // Not an error while it is half written, like "0." or "1/".
                        supportingText = {
                            Text(
                                if (quantityFits) "${said(amount)} × ${money(cents(totalPrice / amount))} = ${money(totalPrice)}"
                                else "Con punto o con fracción: 0.10 o 1/8",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        textStyle = LocalTextStyle.current.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepButton("−", canTakeOne(amount)) { chooseAmount(amount - 1) }
                    Text(
                        text = quantityLabel(amount),
                        fontSize = quantityLabel(amount).length.let { if (it > 6) 24.sp else if (it > 3) 34.sp else 48.sp },
                        maxLines = 1,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(140.dp)
                    )
                    StepButton("+", quantity < MAX_QUANTITY_SOLD) { chooseAmount(if (measured == null) clampQuantity(quantity, 1) else amount + 1) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (if (measured != null || !product.sellsParts) WHOLE_BUTTONS else PART_BUTTONS).forEach { number ->
                        OutlinedButton(
                            onClick = { chooseAmount(number) },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text(quantityLabel(number), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(60.dp)
                    ) {
                        Text("Cancelar", fontSize = 16.sp)
                    }
                    Button(
                        onClick = {
                            onAddToCart(
                                CartItem(
                                    id = editingCartItem?.id ?: UUID.randomUUID().toString(),
                                    productId = product.id,
                                    productName = product.name,
                                    emoji = product.emoji,
                                    basePrice = basePrice,
                                    quantity = quantity,
                                    selectedCustomizations = selected,
                                    extraNotes = extraNotes,
                                    totalPrice = totalPrice,
                                    categoryId = product.categoryId,
                                    rentPer = product.rentPer?.name,
                                    rentTimes = if (product.rentPer == null) 1 else rentTimes,
                                    ownPrice = ownPrice
                                )
                            )
                        },
                        enabled = quantityFits && (priceText == null || ownPrice != null),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(2f).height(60.dp)
                    ) {
                        Text(
                            "${if (isEditMode) "Actualizar" else "Agregar"} ${said(amount)} · ${money(totalPrice)}",
                            textAlign = TextAlign.Center,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/** For how long, and when it comes back. (spec 34, Req 3.2) */
@Composable
private fun RentTime(per: RentPer, times: Int, onChange: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lo renta ${per.text(times)}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Regresa el ${shortDate(per.until(System.currentTimeMillis(), times))}", fontSize = 14.sp)
            }
            FilledTonalButton({ onChange(times - 1) }, enabled = times > 1) { Text("−", fontSize = 24.sp) }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton({ onChange(times + 1) }, enabled = times < MAX_RENT_TIMES) { Text("+", fontSize = 24.sp) }
        }
    }
}

private val WHOLE_BUTTONS = listOf(1.0, 2.0, 3.0, 5.0, 10.0)
private val PART_BUTTONS = listOf(0.25, 1.0 / 3, 0.5, 0.75, 1.0)

private fun noteParts(notes: String): List<String> = notes.split(", ").filter { it.isNotBlank() }

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
    )
}

@Composable
private fun ChoiceRow(
    label: String,
    price: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Row(Modifier.padding(horizontal = 16.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.padding(end = 10.dp))
            }
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (price.isNotEmpty()) Text(price, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StepButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.width(100.dp).height(72.dp)
    ) {
        Text(symbol, fontSize = 36.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Collects all selected customizations from checkbox and radio state maps.
 */
private fun buildSelectedCustomizations(
    customizationGroups: List<CustomizationGroupEntity>,
    customizationOptions: Map<String, List<CustomizationOptionEntity>>,
    checkboxSelections: Map<String, Boolean>,
    radioSelections: Map<String, String>
): List<SelectedCustomization> {
    val selected = mutableListOf<SelectedCustomization>()

    customizationGroups.forEach { group ->
        val options = customizationOptions[group.id].orEmpty()

        when (group.selectionType) {
            "multiple_checkboxes" -> {
                options.forEach { option ->
                    if (checkboxSelections[option.id] == true) {
                        selected.add(
                            SelectedCustomization(
                                optionId = option.id,
                                optionName = option.optionName,
                                extraPrice = option.extraPrice
                            )
                        )
                    }
                }
            }

            "single_option" -> {
                val selectedId = radioSelections[group.id]
                if (selectedId != null) {
                    val option = options.find { it.id == selectedId }
                    if (option != null) {
                        selected.add(
                            SelectedCustomization(
                                optionId = option.id,
                                optionName = option.optionName,
                                extraPrice = option.extraPrice
                            )
                        )
                    }
                }
            }
        }
    }

    return selected
}
