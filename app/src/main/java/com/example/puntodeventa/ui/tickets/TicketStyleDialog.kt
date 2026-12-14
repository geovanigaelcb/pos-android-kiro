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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader

/** Changes the letter size and the texts of both tickets, with the result drawn beside them. */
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
    var showKitchen by remember { mutableStateOf(false) }
    val hasName = style.businessName.isNotBlank()

    AppDialog(onDismiss = onDismiss, wide = 1040, dismissOnOutside = false) {
        DialogHeader(
            icon = Icons.Rounded.Edit,
            title = "Modificar tickets",
            subtitle = "A la derecha ves cómo van a salir",
            onClose = onDismiss,
            actions = {
                OutlinedButton(onClick = { onPrintSample(style) }, enabled = hasName && !isPrinting) {
                    Text("Imprimir prueba")
                }
                Button(onClick = { onSave(style) }, enabled = hasName) { Text("Guardar") }
            }
        )
        // Always the full height, so the buttons stay in place when the ticket gets longer or shorter.
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SizeChooser("Letra del ticket del cliente", style.clientSize) {
                    style = style.copy(clientSize = it)
                    showKitchen = false
                }
                SizeChooser("Letra de la comanda (cocina)", style.kitchenSize) {
                    style = style.copy(kitchenSize = it)
                    showKitchen = true
                }
                TicketTextField("Nombre del negocio", style.businessName, isError = !hasName) {
                    style = style.copy(businessName = it)
                }
                TicketTextField("Agradecimiento", style.thanks) { style = style.copy(thanks = it) }
                TicketTextField("Última línea", style.closing) { style = style.copy(closing = it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Frase de la suerte en el ticket del cliente", Modifier.weight(1f))
                    Switch(
                        checked = style.showPhrase,
                        onCheckedChange = {
                            style = style.copy(showPhrase = it)
                            showKitchen = false
                        }
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!showKitchen, { showKitchen = false }, { Text("Cliente") })
                    FilterChip(showKitchen, { showKitchen = true }, { Text("Comanda") })
                }
                val rows = remember(style, showKitchen, paperSize) {
                    val sample = SampleOrder(style)
                    paperRows(
                        if (showKitchen) {
                            EscPosPrinterLan.kitchenTicket(
                                sample.kitchen.header, sample.kitchen.items, sample.kitchen.footer,
                                paperSize, style.kitchenSize
                            )
                        } else {
                            EscPosPrinterLan.clientTicket(sample.client, paperSize, style.clientSize)
                        }
                    )
                }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(4.dp)) {
                    TicketPaper(rows, paperSize, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun SizeChooser(title: String, selected: TicketSize, onSelected: (TicketSize) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TicketSize.entries.forEach { size ->
                FilterChip(size == selected, { onSelected(size) }, { Text(size.label) })
            }
        }
    }
}

@Composable
private fun TicketTextField(label: String, value: String, isError: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(TicketStyle.MAX_TEXT)) },
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = if (isError) ({ Text("Escribe un nombre") }) else null,
        modifier = Modifier.fillMaxWidth()
    )
}
