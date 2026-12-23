package com.example.puntodeventa.ui.tickets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.model.QuantityAs
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.model.TicketText
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.StepSection
import com.example.puntodeventa.ui.pos.CategoryChip

/** The same window, opened from Settings. */
@Composable
fun TicketDesignDialog(viewModel: TicketHistoryViewModel, onDismiss: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(state.message, state.errorMessage) {
        (state.errorMessage ?: state.message)?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearMessage()
        }
    }
    TicketStyleDialog(
        current = state.ticketStyle,
        paperSize = state.paperSize,
        isPrinting = state.reprintingOrderId != null,
        onPrintSample = viewModel::printSample,
        onSave = {
            viewModel.saveStyle(it)
            Toast.makeText(context, "Listo: así saldrán los tickets", Toast.LENGTH_LONG).show()
            viewModel.clearMessage()
            onDismiss()
        },
        onDismiss = onDismiss
    )
}

/** Changes each ticket on its own, client or kitchen, with the result drawn beside it. */
@Composable
internal fun TicketStyleDialog(
    current: TicketStyle,
    paperSize: Int,
    isPrinting: Boolean,
    onPrintSample: (TicketStyle) -> Unit,
    onSave: (TicketStyle) -> Unit,
    onDismiss: () -> Unit
) {
    var style by remember { mutableStateOf(current) }
    var kitchen by remember { mutableStateOf(false) }
    val design = if (kitchen) style.kitchen else style.client

    AppDialog(onDismiss = onDismiss, wide = 1040, dismissOnOutside = false) {
        DialogHeader(
            icon = Icons.Rounded.Edit,
            title = "Diseño de los tickets",
            subtitle = "Elige cuál quieres cambiar; el otro se queda igual",
            onClose = onDismiss,
            actions = {
                OutlinedButton(onClick = { onPrintSample(style) }, enabled = !isPrinting) { Text("Imprimir prueba") }
                Button(onClick = { onSave(style) }) { Text("Guardar") }
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryChip("Ticket del cliente", !kitchen) { kitchen = false }
            CategoryChip("Comanda (cocina)", kitchen) { kitchen = true }
        }
        // Always the full height, so the buttons stay in place when the ticket gets longer or shorter.
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            // Each ticket starts at the top of its own list.
            key(kitchen) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DesignForm(design, kitchen) {
                        style = if (kitchen) style.copy(kitchen = it) else style.copy(client = it)
                    }
                    TextButton(onClick = {
                        style = if (kitchen) style.copy(client = design) else style.copy(kitchen = design)
                    }) {
                        Text(if (kitchen) "Poner lo mismo en el del cliente" else "Poner lo mismo en la comanda")
                    }
                }
                val rows = remember(design, kitchen, paperSize) {
                    val sample = SampleOrder(style)
                    paperRows(
                        if (kitchen) {
                            EscPosPrinterLan.kitchenTicket(
                                sample.kitchen.header, sample.kitchen.items, sample.kitchen.footer, paperSize, design
                            )
                        } else {
                            EscPosPrinterLan.clientTicket(sample.client, paperSize, design)
                        }
                    )
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(4.dp)) {
                    TicketPaper(rows, paperSize, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun DesignForm(design: TicketDesign, kitchen: Boolean, onChange: (TicketDesign) -> Unit) {
    StepSection(1, "Arriba") {
    TicketLine("Nombre del negocio", design.businessName) { onChange(design.copy(businessName = it)) }
    if (design.businessName.show) {
        SizeChooser(design.nameSize) { onChange(design.copy(nameSize = it)) }
    }

    }

    StepSection(2, if (kitchen) "Productos" else "Productos y total", hint = "Tamaño de letra y símbolos") {
    SizeChooser(design.bodySize) { onChange(design.copy(bodySize = it)) }
    // (spec 32, Req 2.1)
    Text("¿Cómo sale la cantidad?")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuantityAs.entries.forEach { option ->
            FilterChip(design.quantityAs == option, { onChange(design.copy(quantityAs = option)) }, { Text(option.label) })
        }
    }
    Text(
        when (design.quantityAs) {
            QuantityAs.SOLD -> "Ejemplo: 1/8 x Arena"
            QuantityAs.GIVEN -> "Ejemplo: 1 metro cúbico de Arena"
            QuantityAs.BOTH -> "Ejemplo: 1/8 x Arena, y abajo 1 metro cúbico"
        } + if (design.quantityAs == QuantityAs.SOLD) "" else ". Solo en productos que dicen cuánto das en cada venta."
    )
    Text("Símbolos (hasta 3, sin números). Ej: x  *  -  /  >  #")
    // In small letters the client ticket is a table, with the quantity in its own column.
    val quantityInColumn = !kitchen && design.bodySize == TicketSize.NORMAL
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!quantityInColumn) SymbolField("Cantidad", design.quantitySymbol, Modifier.weight(1f)) {
            onChange(design.copy(quantitySymbol = it))
        }
        SymbolField("Opciones", design.optionSymbol, Modifier.weight(1f)) {
            onChange(design.copy(optionSymbol = it))
        }
        SymbolField("Notas", design.noteSymbol, Modifier.weight(1f)) {
            onChange(design.copy(noteSymbol = it))
        }
    }
    if (kitchen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShowSwitch("Espacio antes del total", design.spaceBeforeTotal) {
                onChange(design.copy(spaceBeforeTotal = it))
            }
            Text("Espacio antes del total")
        }
    }

    }

    StepSection(3, "Abajo") {
    TicketLine("Agradecimiento", design.thanks) { onChange(design.copy(thanks = it)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ShowSwitch("Frase de la suerte", design.showPhrase) { onChange(design.copy(showPhrase = it)) }
        Text("Frase de la suerte")
    }
    TicketLine("Última línea", design.closing) { onChange(design.copy(closing = it)) }
    if (design.thanks.show || design.showPhrase || design.closing.show) {
        SizeChooser(design.endSize) { onChange(design.copy(endSize = it)) }
    }
    }
}

@Composable
private fun SizeChooser(selected: TicketSize, onSelected: (TicketSize) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Letra")
        TicketSize.entries.forEach { size ->
            FilterChip(size == selected, { onSelected(size) }, { Text(size.label) })
        }
    }
}

/** The switch takes the line out of the ticket; what it says is kept for when it comes back. */
@Composable
private fun TicketLine(label: String, line: TicketText, onChange: (TicketText) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ShowSwitch(label, line.show) { onChange(line.copy(show = it)) }
        OutlinedTextField(
            value = line.text,
            onValueChange = { onChange(line.copy(text = it.take(TicketStyle.MAX_TEXT))) },
            label = { Text(if (line.show) label else "$label (no sale)") },
            enabled = line.show,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}

/** A short sign, like x, *, - or /. Up to three, and no numbers. */
@Composable
private fun SymbolField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filterNot(Char::isDigit).take(TicketStyle.MAX_SYMBOL)) },
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun ShowSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    AppSwitch(checked, onChange, Modifier.semantics { contentDescription = "Mostrar $label" })
}
