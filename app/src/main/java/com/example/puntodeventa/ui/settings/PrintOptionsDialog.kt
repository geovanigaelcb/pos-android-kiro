package com.example.puntodeventa.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.IfPrinterFails
import com.example.puntodeventa.data.model.PrintOptions
import com.example.puntodeventa.data.model.WhenCharging
import com.example.puntodeventa.data.repository.SaleOptionsRepository
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader

/** With or without ticket, which ones, and what to do if the printer is off. Saved on each tap. (spec 28) */
@Composable
fun PrintOptionsDialog(options: SaleOptionsRepository, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(options.printing) }
    fun change(new: PrintOptions) {
        chosen = new
        options.printing = new
    }
    AppDialog(onDismiss = onDismiss, wide = 620) {
        DialogHeader(Icons.Rounded.Receipt, "Imprimir al cobrar", "Se guarda solo al elegir", onDismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Title("¿Con ticket o sin ticket?")
            WhenCharging.entries.forEach {
                Choice(it.label, it.detail, it == chosen.whenCharging) { change(chosen.copy(whenCharging = it)) }
            }
            if (chosen.whenCharging != WhenCharging.NEVER) {
                Title("¿Qué sale?")
                Toggle("Ticket del cliente", chosen.client) { change(chosen.copy(client = it)) }
                Toggle("Comanda (cocina)", chosen.kitchen) { change(chosen.copy(kitchen = it)) }
                if (!chosen.prints) {
                    Text("Con los dos apagados no se imprime nada.", color = MaterialTheme.colorScheme.error)
                }
            }
            if (chosen.prints) {
                Title("Si la impresora no responde")
                IfPrinterFails.entries.forEach {
                    Choice(it.label, it.detail, it == chosen.ifFails) { change(chosen.copy(ifFails = it)) }
                }
            }
            Text(
                "El ticket siempre queda guardado en Tickets, por si lo quieres imprimir después.",
                Modifier.padding(top = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, Modifier.padding(top = 10.dp, bottom = 2.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Choice(label: String, detail: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null, Modifier.padding(end = 12.dp))
        Column {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(detail, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f))
        AppSwitch(on, onCheckedChange = null)
    }
}
