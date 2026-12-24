package com.example.puntodeventa.ui.rentals

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.Rental
import com.example.puntodeventa.data.model.quantityLabel
import com.example.puntodeventa.data.model.shortDate
import com.example.puntodeventa.data.model.timeBetween
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.ScreenHeader
import com.example.puntodeventa.ui.pos.CategoryChip
import com.example.puntodeventa.ui.stats.StatsFormatters
import com.example.puntodeventa.ui.tickets.ticketNumberIn
import kotlinx.coroutines.delay

/** What is rented, who has it and what is late. (spec 34, Req 3.4) */
@Composable
fun RentalsScreen(viewModel: RentalsViewModel) {
    val out by viewModel.out.collectAsStateWithLifecycle()
    val returned by viewModel.returned.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var past by rememberSaveable { mutableStateOf(false) }
    var closing by remember { mutableStateOf<Rental?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearMessage()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Rentas", "Quién tiene tus cosas y cuándo las regresa")
        val rented = out ?: return@Column
        Row(Modifier.padding(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryChip("Rentado · ${rented.size}", !past) { past = false }
            CategoryChip("Ya regresó", past) { past = true }
        }
        val shown = if (past) returned else rented
        if (shown.isEmpty()) {
            Text(
                if (past) "Todavía no regresa nada."
                else "No hay nada rentado. Para rentar algo, enciende «Se renta» en Productos y véndelo como siempre.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth().padding(24.dp, 80.dp)
            )
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(330.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(shown, key = { it.itemId }) { rental -> RentalCard(rental, now) { closing = rental } }
        }
    }

    closing?.let { rental ->
        ConfirmDialog(
            icon = Icons.Rounded.EventRepeat,
            title = "¿Ya regresó ${rental.productName}?",
            message = "Lo tenía ${StatsFormatters.displayCustomerName(rental.customerName)}. Si lo cuentas en Inventario, se vuelve a sumar.",
            confirmText = "Sí, ya regresó",
            onConfirm = {
                closing = null
                viewModel.giveBack(rental)
            },
            onDismiss = { closing = null }
        )
    }
}

@Composable
private fun RentalCard(rental: Rental, now: Long, onReturn: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    StatsFormatters.displayCustomerName(rental.customerName),
                    fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ticketNumberIn(rental.ticketText)?.let {
                    Text("#$it", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text("${quantityLabel(rental.quantity)} x ${rental.productName}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text("Se lo llevó el ${shortDate(rental.since)}", color = muted)
            val returnedAt = rental.returnedAt
            val end = returnedAt ?: now
            val late = end > rental.until
            Text("Debe regresar el ${shortDate(rental.until)}", color = muted)
            Text(
                when {
                    returnedAt != null -> "Regresó el ${shortDate(returnedAt)}" + if (late) ", ${timeBetween(end, rental.until)} tarde" else ""
                    late -> "Va tarde ${timeBetween(end, rental.until)}"
                    else -> "Le quedan ${timeBetween(end, rental.until)}"
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            if (returnedAt == null) Button(onClick = onReturn, modifier = Modifier.fillMaxWidth()) { Text("Ya regresó") }
        }
    }
}
