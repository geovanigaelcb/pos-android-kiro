package com.example.puntodeventa.ui.pos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.TicketResult

/** Confirmation after a sale: change to hand back, reprint and start the next order. */
@Composable
fun OrderDoneScreen(order: CompletedOrder, onReprint: () -> Unit, onNewOrder: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PayGreen, modifier = Modifier.size(120.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            "Pedido #${order.folio} ${if (order.paid) "cobrado" else "guardado"}",
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            if (order.change > 0) "Entrega de cambio" else "Total",
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            money(if (order.change > 0) order.change else order.total),
            fontSize = 100.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (order.change > 0) ChangePicture(order.change)
        if (order.owed > 0) {
            Text(
                "Le faltan ${money(order.owed)}. Lo encuentras en «Por cobrar»",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(top = 20.dp)
        ) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                val failed = order.ticket == TicketResult.FAILED
                Icon(Icons.Rounded.Print, contentDescription = null, tint = if (failed) MaterialTheme.colorScheme.error else PayGreen)
                Spacer(Modifier.width(10.dp))
                Text(
                    when (order.ticket) {
                        TicketResult.PRINTED -> "Ticket impreso"
                        TicketResult.NONE -> "Sin ticket: quedó guardado en Tickets"
                        TicketResult.FAILED -> "No salió el ticket: revisa la impresora"
                    },
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FilledTonalButton(onClick = onReprint, modifier = Modifier.width(260.dp).height(72.dp)) {
                Icon(Icons.Rounded.Print, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    when (order.ticket) {
                        TicketResult.PRINTED -> "Reimprimir"
                        TicketResult.NONE -> "Imprimir ticket"
                        TicketResult.FAILED -> "Intentar otra vez"
                    },
                    fontSize = 18.sp
                )
            }
            Button(onClick = onNewOrder, modifier = Modifier.width(300.dp).height(72.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Nuevo pedido", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
