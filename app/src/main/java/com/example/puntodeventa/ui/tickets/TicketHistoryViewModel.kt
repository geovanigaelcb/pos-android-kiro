package com.example.puntodeventa.ui.tickets

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.TicketNumberRepository
import com.example.puntodeventa.data.repository.TicketStyleRepository
import com.example.puntodeventa.ui.stats.StatsViewModel
import com.example.puntodeventa.ui.stats.TimeFilter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException

class TicketHistoryViewModel(
    private val orderRepository: OrderRepository,
    private val printerPreferencesRepository: PrinterPreferencesRepository,
    private val ticketNumbers: TicketNumberRepository? = null,
    private val ticketStyles: TicketStyleRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TicketHistoryUiState())
    val uiState: StateFlow<TicketHistoryUiState> = _uiState.asStateFlow()

    private var queryJob: Job? = null

    init {
        loadOrders(TimeFilter.TODAY)
        loadStyle()
    }

    fun onFilterChange(filter: TimeFilter) {
        if (filter == TimeFilter.CUSTOM) {
            _uiState.update { it.copy(showDateRangePicker = true) }
        } else {
            _uiState.update {
                it.copy(
                    selectedFilter = filter,
                    customStartMillis = null,
                    customEndMillis = null
                )
            }
            loadOrders(filter)
        }
    }

    fun onDateRangeSelected(startMillis: Long, endMillis: Long) {
        val zone = ZoneId.systemDefault()
        val endDate = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDate()
        val adjustedEnd = endDate.atTime(LocalTime.of(23, 59, 59, 999_000_000))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        _uiState.update {
            it.copy(
                selectedFilter = TimeFilter.CUSTOM,
                customStartMillis = startMillis,
                customEndMillis = adjustedEnd,
                showDateRangePicker = false
            )
        }
        loadOrdersWithRange(startMillis, adjustedEnd)
    }

    fun onDateRangePickerDismissed() {
        _uiState.update { it.copy(showDateRangePicker = false) }
    }

    fun refresh() {
        val state = _uiState.value
        val start = state.customStartMillis
        val end = state.customEndMillis
        if (start != null && end != null) loadOrdersWithRange(start, end) else loadOrders(state.selectedFilter)
        loadNextNumber()
        loadStyle()
    }

    /** The preview uses the paper of the printer in use. */
    private fun loadStyle() {
        val printer = runCatching { printerPreferencesRepository.getPrinters().firstOrNull { it.isActive } }.getOrNull()
        _uiState.update {
            it.copy(ticketStyle = ticketStyles?.load() ?: TicketStyle(), paperSize = printer?.paperSize ?: it.paperSize)
        }
    }

    /** Used from the next ticket on; the sizes also apply when an old one is printed again. */
    fun saveStyle(style: TicketStyle) {
        ticketStyles?.save(style)
        loadStyle()
        _uiState.update { it.copy(message = "Listo: así saldrán los tickets") }
    }

    /** Prints both tickets of a made-up order. Nothing is sold or saved. */
    fun printSample(style: TicketStyle) {
        val sample = SampleOrder(style)
        print(SAMPLE_ID) { printer ->
            EscPosPrinterLan.printOrder(
                printer, sample.client, sample.kitchen.header, sample.kitchen.items, sample.kitchen.footer, style
            )
        }
    }

    /** The next ticket is 001 again. Past sales are kept. */
    fun restartNumbers() {
        val numbers = ticketNumbers ?: return
        viewModelScope.launch {
            try {
                numbers.restart(orderRepository.getOrderCount())
                _uiState.update { it.copy(nextNumber = 1, message = "Listo: el siguiente ticket será el 001") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "No se pudo reiniciar: ${e.message}") }
            }
        }
    }

    suspend fun paidFor(orderId: String): Double = orderRepository.paidFor(orderId)

    /** The sale stays in the list, marked as cancelled. (spec 25, Req 3.1) */
    fun cancelSale(orderId: String, reason: String) {
        viewModelScope.launch {
            try {
                orderRepository.cancel(orderId, reason)
                refresh()
                _uiState.update { it.copy(message = "Venta cancelada") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "No se pudo cancelar: ${e.message}") }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }

    private fun loadNextNumber() {
        val numbers = ticketNumbers ?: return
        viewModelScope.launch {
            try {
                val next = numbers.next(orderRepository.getOrderCount())
                _uiState.update { it.copy(nextNumber = next) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message) }
            }
        }
    }

    fun onReprintTicket(order: OrderEntity) {
        val ticketText = order.clientTicketText
        if (ticketText.isNullOrBlank()) {
            Log.w(TAG, "Reprint requested but clientTicketText is null/blank for order ${order.id}")
            return
        }
        val design = _uiState.value.ticketStyle.client
        print(order.id) { printer ->
            EscPosPrinterLan.printTicket(
                ipAddress = printer.ipAddress,
                ticketText = ticketText,
                port = printer.port,
                paperSize = printer.paperSize,
                autoCut = printer.autoCut,
                design = design
            )
        }
    }

    /** Sends one job to every active printer, one job at a time. */
    private fun print(jobId: String, send: suspend (PrinterConfig) -> Unit) {
        if (_uiState.value.reprintingOrderId != null) return
        val activePrinters = printerPreferencesRepository.getPrinters().filter { it.isActive }
        if (activePrinters.isEmpty()) {
            Log.w(TAG, "Print requested but no active printers are configured")
            _uiState.update { it.copy(errorMessage = "No hay impresoras activas configuradas") }
            return
        }

        // Marked before anything suspends, so more taps find it.
        _uiState.update { it.copy(reprintingOrderId = jobId) }
        viewModelScope.launch {
            try {
                activePrinters.forEach { send(it) }
                _uiState.update { it.copy(message = "Ticket enviado a la impresora") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "No se pudo imprimir: ${e.message}") }
            } finally {
                _uiState.update { it.copy(reprintingOrderId = null) }
            }
        }
    }

    private fun loadOrders(filter: TimeFilter) {
        queryJob?.cancel()
        queryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val (start, end) = StatsViewModel.computeRange(filter)
                val orders = orderRepository.getOrdersByTimeRange(start, end)
                _uiState.update { it.copy(orders = orders, isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }

    private fun loadOrdersWithRange(start: Long, end: Long) {
        queryJob?.cancel()
        queryJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val orders = orderRepository.getOrdersByTimeRange(start, end)
                _uiState.update { it.copy(orders = orders, isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }

    class Factory(
        private val orderRepository: OrderRepository,
        private val printerPreferencesRepository: PrinterPreferencesRepository,
        private val ticketNumbers: TicketNumberRepository? = null,
        private val ticketStyles: TicketStyleRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            TicketHistoryViewModel(orderRepository, printerPreferencesRepository, ticketNumbers, ticketStyles) as T
    }

    companion object {
        private const val TAG = "TicketHistoryVM"
        private const val SAMPLE_ID = "sample"
    }
}
