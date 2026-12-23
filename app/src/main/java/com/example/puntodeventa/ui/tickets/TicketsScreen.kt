package com.example.puntodeventa.ui.tickets

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.example.puntodeventa.ui.debts.CancelSaleDialog
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.ui.common.ScreenHeader
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.stats.DateRangePickerDialog
import com.example.puntodeventa.ui.stats.TimeFilter

@Composable
fun TicketHistoryScreen(
    uiState: TicketHistoryUiState,
    onFilterChange: (TimeFilter) -> Unit,
    onReprintTicket: (OrderEntity) -> Unit,
    onDateRangeSelected: (Long, Long) -> Unit,
    onDateRangePickerDismissed: () -> Unit,
    onRestartNumbers: () -> Unit,
    onMessageShown: () -> Unit,
    onSaveStyle: (TicketStyle) -> Unit,
    onPrintSample: (TicketStyle) -> Unit,
    requestDesign: (() -> Unit) -> Unit = { it() },
    requestCancel: (() -> Unit) -> Unit = { it() },
    paidFor: suspend (String) -> Double = { 0.0 },
    onCancelSale: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var viewing by remember { mutableStateOf<OrderEntity?>(null) }
    var cancelling by remember { mutableStateOf<OrderEntity?>(null) }
    var editingStyle by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message, uiState.errorMessage) {
        (uiState.errorMessage ?: uiState.message)?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            onMessageShown()
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader(
            "Tickets",
            uiState.nextNumber?.let { "El siguiente ticket es el #${it.toString().padStart(3, '0')}" }
                ?: "Consulta y vuelve a imprimir"
        ) {
            FilledTonalButton(onClick = { requestDesign { editingStyle = true } }) {
                Icon(Icons.Rounded.Edit, contentDescription = null)
                Text("Cambiar diseño", Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(onClick = { requestDesign { confirmRestart = true } }) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                Text("Empezar desde 001", Modifier.padding(start = 8.dp))
            }
        }
        TicketFilters(uiState.selectedFilter, onFilterChange)

        when {
            uiState.isLoading || uiState.orders.isEmpty() -> Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator()
                } else {
                    Text("No hay tickets para este periodo", color = MaterialTheme.colorScheme.onBackground)
                }
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 320.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.orders, key = { it.id }) { order ->
                    TicketCard(
                        order = order,
                        isReprinting = uiState.reprintingOrderId == order.id,
                        onView = { viewing = order },
                        onReprint = { onReprintTicket(order) }
                    )
                }
            }
        }
    }

    viewing?.let { order ->
        TicketPaperDialog(
            order = order,
            design = uiState.ticketStyle.client,
            paperSize = uiState.paperSize,
            onReprint = {
                onReprintTicket(order)
                viewing = null
            },
            onDismiss = { viewing = null },
            onCancelSale = {
                requestCancel {
                    cancelling = order
                    viewing = null
                }
            }
        )
    }

    cancelling?.let { order ->
        val paid by produceState(0.0, order.id) { value = paidFor(order.id) }
        CancelSaleDialog(order, paid, { cancelling = null }) { reason ->
            onCancelSale(order.id, reason)
            cancelling = null
        }
    }

    if (editingStyle) {
        TicketStyleDialog(
            current = uiState.ticketStyle,
            paperSize = uiState.paperSize,
            isPrinting = uiState.reprintingOrderId != null,
            onPrintSample = onPrintSample,
            onSave = {
                onSaveStyle(it)
                editingStyle = false
            },
            onDismiss = { editingStyle = false }
        )
    }

    if (confirmRestart) {
        ConfirmDialog(
            icon = Icons.Rounded.RestartAlt,
            title = "¿Empezar desde 001?",
            message = "El siguiente ticket saldrá con el número 001. Tus ventas y estadísticas no se borran.",
            confirmText = "Sí, empezar",
            onConfirm = {
                onRestartNumbers()
                confirmRestart = false
            },
            onDismiss = { confirmRestart = false }
        )
    }

    if (uiState.showDateRangePicker) {
        DateRangePickerDialog(
            onConfirm = onDateRangeSelected,
            onDismiss = onDateRangePickerDismissed,
            initialStartMillis = uiState.customStartMillis,
            initialEndMillis = uiState.customEndMillis
        )
    }
}
