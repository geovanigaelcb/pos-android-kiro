package com.example.puntodeventa.ui.tickets

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var viewing by remember { mutableStateOf<OrderEntity?>(null) }
    var editingStyle by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message, uiState.errorMessage) {
        (uiState.errorMessage ?: uiState.message)?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            onMessageShown()
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TicketHistoryTopBar(
                nextNumber = uiState.nextNumber,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = { editingStyle = true }, modifier = Modifier.padding(end = 10.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = null)
                Text("Modificar tickets", Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(onClick = { confirmRestart = true }) {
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
            size = uiState.ticketStyle.clientSize,
            paperSize = uiState.paperSize,
            onReprint = {
                onReprintTicket(order)
                viewing = null
            },
            onDismiss = { viewing = null }
        )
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
