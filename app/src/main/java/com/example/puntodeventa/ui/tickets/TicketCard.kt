package com.example.puntodeventa.ui.tickets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.STATUS_CANCELLED
import com.example.puntodeventa.data.model.isOwed
import androidx.compose.material3.TextButton
import com.example.puntodeventa.data.model.STATUS_PAID
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.stats.StatsFormatters

private val OWED_COLOR = Color(0xFFE08A3C)
private val TICKET_NUMBER = Regex("Ticket: (\\S+)")

/** The number printed on the ticket, or null for orders saved without its text. */
internal fun ticketNumberOf(order: OrderEntity): String? = ticketNumberIn(order.clientTicketText)

internal fun ticketNumberIn(text: String?): String? = text?.let { TICKET_NUMBER.find(it)?.groupValues?.get(1) }

@Composable
fun TicketCard(
    order: OrderEntity,
    isReprinting: Boolean,
    onView: () -> Unit,
    onReprint: () -> Unit,
    modifier: Modifier = Modifier
) {
    val owed = isOwed(order.status)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ticketNumberOf(order)?.let { "#$it" } ?: "Sin número",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    StatsFormatters.formatDateTime(order.timestamp),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                StatsFormatters.displayCustomerName(order.customerName),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    StatsFormatters.formatCurrency(order.totalAmount),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                val cancelled = order.status == STATUS_CANCELLED
                val tint = if (cancelled) MaterialTheme.colorScheme.error else if (owed) OWED_COLOR else MaterialTheme.colorScheme.tertiary
                Surface(shape = RoundedCornerShape(50), color = tint.copy(alpha = 0.16f)) {
                    Text(
                        if (owed || cancelled) order.status else STATUS_PAID,
                        color = tint,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onView, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, Modifier.size(18.dp))
                    Text("Ver", Modifier.padding(start = 6.dp))
                }
                Button(onClick = onReprint, enabled = !isReprinting, modifier = Modifier.weight(1f)) {
                    if (isReprinting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Print, contentDescription = null, Modifier.size(18.dp))
                    }
                    Text("Imprimir", Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/** The ticket as it comes out of the printer. */
@Composable
fun TicketPaperDialog(
    order: OrderEntity,
    design: TicketDesign,
    paperSize: Int,
    onReprint: () -> Unit,
    onDismiss: () -> Unit,
    onCancelSale: () -> Unit = {}
) {
    AppDialog(onDismiss = onDismiss, wide = 520) {
        DialogHeader(
            icon = Icons.Rounded.Receipt,
            title = "Ticket ${ticketNumberOf(order)?.let { "#$it" }.orEmpty()}",
            subtitle = if (order.status == STATUS_CANCELLED) "Cancelado: ${order.cancelReason.orEmpty()}" else "Así sale impreso",
            onClose = onDismiss
        )
        Box(
            Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            val text = order.clientTicketText
            if (text.isNullOrBlank()) {
                Text("Sin texto de ticket disponible")
            } else {
                val rows = remember(text, design, paperSize) {
                    paperRows(EscPosPrinterLan.clientTicket(text, paperSize, design))
                }
                TicketPaper(rows, paperSize, Modifier.padding(4.dp).fillMaxWidth())
            }
        }
        Button(
            onClick = onReprint,
            enabled = !order.clientTicketText.isNullOrBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Print, contentDescription = null)
            Text("Imprimir otra vez", Modifier.padding(start = 8.dp))
        }
        // (spec 25, Req 3.1)
        if (order.status != STATUS_CANCELLED) {
            TextButton(onClick = onCancelSale, modifier = Modifier.fillMaxWidth()) {
                Text("Cancelar esta venta", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
