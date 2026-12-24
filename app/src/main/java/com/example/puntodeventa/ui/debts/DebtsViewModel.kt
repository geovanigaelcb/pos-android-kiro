package com.example.puntodeventa.ui.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.local.Debt
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.local.OrderItemCustomizationEntity
import com.example.puntodeventa.data.local.OrderItemEntity
import com.example.puntodeventa.data.local.PaymentEntity
import com.example.puntodeventa.data.model.isSaidExactly
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.OrderChange
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.SaleOptionsRepository
import com.example.puntodeventa.data.repository.TicketStyleRepository
import com.example.puntodeventa.ui.pos.CartItem
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import com.example.puntodeventa.ui.pos.money
import com.example.puntodeventa.ui.tickets.ticketNumberOf
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DebtAge(val label: String) { ALL("Todos"), TODAY("De hoy"), WEEK("Últimos 7 días"), OLDER("Más viejos") }

enum class DebtPaid(val label: String) { ALL("Con y sin abono"), SOME("Con abono"), NONE("Sin abono") }

enum class DebtSort(val label: String) { NEWEST("Más nuevos"), OLDEST("Más viejos"), MOST("Deben más"), NAME("Por nombre") }

data class DebtFilter(
    val search: String = "",
    val age: DebtAge = DebtAge.ALL,
    val paid: DebtPaid = DebtPaid.ALL,
    val sort: DebtSort = DebtSort.NEWEST
)

/** What the screen shows of everything that is owed. (spec 25, Req 2.2) */
fun filterDebts(debts: List<Debt>, filter: DebtFilter, today: LocalDate, zone: ZoneId): List<Debt> {
    val startOfToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val startOfWeek = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
    val search = filter.search.trim().removePrefix("#")
    val shown = debts.filter { debt ->
        val time = debt.order.timestamp
        (search.isEmpty() || debt.order.customerName.orEmpty().contains(search, ignoreCase = true) ||
            ticketNumberOf(debt.order).orEmpty().contains(search)) &&
            when (filter.age) {
                DebtAge.ALL -> true
                DebtAge.TODAY -> time >= startOfToday
                DebtAge.WEEK -> time >= startOfWeek
                DebtAge.OLDER -> time < startOfWeek
            } &&
            when (filter.paid) {
                DebtPaid.ALL -> true
                DebtPaid.SOME -> debt.paid > 0
                DebtPaid.NONE -> debt.paid <= 0
            }
    }
    return when (filter.sort) {
        DebtSort.NEWEST -> shown.sortedByDescending { it.order.timestamp }
        DebtSort.OLDEST -> shown.sortedBy { it.order.timestamp }
        DebtSort.MOST -> shown.sortedByDescending { it.owed }
        DebtSort.NAME -> shown.sortedBy { it.order.customerName.orEmpty().trim().lowercase().ifEmpty { "\uFFFF" } }
    }
}

/** [given] is what was sold in its own measure, "12.213 metros cúbicos". (spec 33, Req 2.2) */
data class DebtLine(val item: OrderItemEntity, val extras: List<String>, val given: String? = null)

data class DebtDetail(val debt: Debt, val lines: List<DebtLine>, val payments: List<PaymentEntity>)

@OptIn(ExperimentalCoroutinesApi::class)
class DebtsViewModel(
    private val orders: OrderRepository,
    private val printers: PrinterPreferencesRepository,
    private val styles: TicketStyleRepository,
    private val saleOptions: SaleOptionsRepository? = null
) : ViewModel() {

    /** Whether this business prints kitchen tickets. (spec 28, Req 3.1) */
    val tellsKitchen: Boolean get() = saleOptions?.printing?.printsKitchen ?: true

    /** Null until it is read for the first time. */
    val debts: StateFlow<List<Debt>?> =
        orders.getPendingOrdersFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _filter = MutableStateFlow(DebtFilter())
    val filter: StateFlow<DebtFilter> = _filter.asStateFlow()

    private val openId = MutableStateFlow<String?>(null)

    /** The order on screen, or null; it closes by itself once it is paid or cancelled. */
    val detail: StateFlow<DebtDetail?> = openId.flatMapLatest { id ->
        if (id == null) flowOf(null)
        else combine(
            orders.getPendingOrdersFlow(), orders.itemsFlow(id), orders.customizationsFlow(id), orders.paymentsFlow(id)
        ) { all, items, extras, payments ->
            val byItem = extras.groupBy { it.orderItemId }
            val gives = orders.gives()
            all.firstOrNull { it.order.id == id }?.let { debt ->
                DebtDetail(debt, items.map { item ->
                    DebtLine(item, byItem[item.id].orEmpty().map { it.optionName }, gives[item.productId]?.ticketText(item.quantity, pieces = !isSaidExactly(item.quantity)))
                }, payments)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }
    fun setFilter(filter: DebtFilter) { _filter.value = filter }
    fun open(orderId: String?) { openId.value = orderId }

    fun pay(orderId: String, method: PaymentMethod, amount: Double) = change {
        val change = orders.addPayment(orderId, method, amount)
        if (change.owed > 0) "Abono anotado. Le faltan ${money(change.owed)}" else "Listo: ya terminó de pagar"
    }

    /** (spec 30, Req 2) */
    fun payItem(orderId: String, item: OrderItemEntity, method: PaymentMethod, amount: Double) = change {
        val change = orders.payItem(orderId, item.id, method, amount)
        if (change.owed > 0) "Anotado: ${money(amount)} de ${item.productName}. Le faltan ${money(change.owed)}"
        else "Listo: ya terminó de pagar"
    }

    fun setQuantity(orderId: String, itemId: String, quantity: Double) = change { told(orders.setQuantity(orderId, itemId, quantity)) }

    fun addDiscount(orderId: String, extra: Double?) = change {
        val change = orders.addDiscount(orderId, extra)
        told(change) ?: "Descuento guardado. Le faltan ${money(change.owed)}"
    }

    fun cancel(orderId: String, reason: String) = change {
        orders.cancel(orderId, reason)
        "Venta cancelada"
    }

    /** Adds the products and, if asked, tells only the kitchen about them; [onSaved] runs once they are in. (spec 30, Req 3) */
    fun addItems(order: OrderEntity, lines: List<CartItem>, tellKitchen: Boolean, onSaved: () -> Unit) = change {
        val now = System.currentTimeMillis()
        val added = lines.filterNot { it.isDivider }.map { line ->
            line to OrderItemEntity(
                id = UUID.randomUUID().toString(), orderId = order.id, productId = line.productId, productName = line.productName,
                quantity = line.quantity, basePrice = line.basePrice, totalPrice = line.totalPrice,
                extraNotes = line.notesAt(now).ifBlank { null }, rentUntil = line.rentUntil(now)
            )
        }
        val change = orders.addItems(order.id, added.map { it.second }, added.flatMap { (line, item) ->
            line.selectedCustomizations.map {
                OrderItemCustomizationEntity(UUID.randomUUID().toString(), item.id, it.optionName, it.extraPrice, it.optionId)
            }
        })
        onSaved()
        if (tellKitchen) {
            try {
                printKitchen(order, lines, now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@change "Se agregó, pero no se imprimió en cocina: ${e.message}"
            }
        }
        "Agregado. Ahora debe ${money(change.owed)}"
    }

    fun print(order: OrderEntity) = change {
        val text = order.clientTicketText ?: error("Este pedido no tiene ticket guardado")
        val design = styles.load().client
        activePrinters().forEach { EscPosPrinterLan.printTicket(it.ipAddress, text, it.port, it.paperSize, it.autoCut, design) }
        "Ticket enviado a la impresora"
    }

    private suspend fun printKitchen(order: OrderEntity, lines: List<CartItem>, now: Long) {
        val design = styles.load().kitchen
        val gives = orders.gives()
        val ticket = TicketFormatter.formatInternalTicketSegmented(
            ticketId = ticketNumberOf(order).orEmpty(),
            dateTime = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date()),
            customerName = order.customerName.orEmpty(),
            paymentStatus = EscPosPrinterLan.ADDED,
            items = lines.map { line ->
                TicketLineItem(
                    line.quantity, line.productName, line.totalPrice,
                    line.selectedCustomizations.map { it.optionName }, line.notesAt(now), line.isDivider,
                    gives[line.productId]
                )
            },
            design = design,
            service = Service.entries.firstOrNull { it.name == order.service }
        )
        activePrinters().forEach {
            EscPosPrinterLan.printInternalTicketWithDoubleHeight(
                it.ipAddress, ticket.header, ticket.items, ticket.footer, it.port, it.paperSize, it.autoCut, design
            )
        }
    }

    private fun activePrinters(): List<PrinterConfig> =
        printers.getPrinters().filter { it.isActive }.ifEmpty { error("No hay impresoras activas") }

    /** Only what the cashier has to act on; the new amounts are already on screen. */
    private fun told(change: OrderChange): String? = when {
        change.refund > 0 -> "Ya había pagado de más: regrésale ${money(change.refund)} en efectivo"
        change.owed <= 0 -> "Con eso ya quedó pagado"
        else -> null
    }

    private fun change(action: suspend () -> String?) {
        // One at a time: a second tap must not write the payment twice.
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                action()?.let { _message.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.message ?: "No se pudo guardar"
            } finally {
                _busy.value = false
            }
        }
    }

    class Factory(
        private val orders: OrderRepository,
        private val printers: PrinterPreferencesRepository,
        private val styles: TicketStyleRepository,
        private val saleOptions: SaleOptionsRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DebtsViewModel(orders, printers, styles, saleOptions) as T
    }

    companion object {
        /** "Hoy", "Hace 3 días": how long someone has owed. */
        fun ageOf(timestamp: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
            val days = today.toEpochDay() - Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate().toEpochDay()
            return when {
                days <= 0 -> "Hoy"
                days == 1L -> "Ayer"
                else -> "Hace $days días"
            }
        }
    }
}
