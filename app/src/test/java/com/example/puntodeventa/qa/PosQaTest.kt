package com.example.puntodeventa.qa

import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.local.OrderItemEntity
import com.example.puntodeventa.data.model.ManualDiscount
import com.example.puntodeventa.data.model.Payment
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.PeriodSummary
import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.CategoryRepository
import com.example.puntodeventa.data.repository.MenuRepository
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.ProductRepository
import com.example.puntodeventa.ui.newproduct.NewProductViewModel
import com.example.puntodeventa.ui.pos.CartItem
import com.example.puntodeventa.ui.pos.PosViewModel
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import com.example.puntodeventa.ui.stats.StatsViewModel
import com.example.puntodeventa.ui.stats.localToPicker
import com.example.puntodeventa.ui.stats.pickerToLocal
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import java.net.ServerSocket
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private fun line(id: String, price: Double, quantity: Number = 1) = CartItem(
    id = id, productId = id, productName = "Producto $id", emoji = "x", basePrice = price,
    quantity = quantity.toDouble(), selectedCustomizations = emptyList(), extraNotes = "", totalPrice = price * quantity.toDouble()
)

private class Till(val dispatcher: TestDispatcher) {
    val categories = mockk<CategoryRepository>()
    val products = mockk<ProductRepository>()
    val orders = mockk<OrderRepository>(relaxed = true)
    val printers = mockk<PrinterPreferencesRepository>()
    val viewModel: PosViewModel

    init {
        every { categories.getCategoriesByMenu(any()) } answers {
            val menu = firstArg<String>()
            flowOf(listOf(Category("cat-$menu", "Cat $menu", menu)))
        }
        every { products.getActiveProductsByCategory(any()) } answers {
            val category = firstArg<String>()
            flowOf(listOf(Product("p-$category", "x", "Item $category", "", 10.0, true, category)))
        }
        every { printers.getPrinters() } returns listOf(PrinterConfig.default("192.168.1.50"))
        coEvery { orders.getOrderCount() } returns 0
        viewModel = PosViewModel(categories, products, orders, "A", printers)
        CoroutineScope(dispatcher).launch { viewModel.uiState.collect {} }
        settle()
    }

    fun settle() = dispatcher.scheduler.advanceUntilIdle()
    val state get() = viewModel.uiState.value
}

/** QA of the flows that hurt most in a point of sale. Each name says what must happen. */
@OptIn(ExperimentalCoroutinesApi::class)
class PosQaTest : StringSpec({

    lateinit var dispatcher: TestDispatcher

    beforeTest {
        dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        mockkObject(EscPosPrinterLan)
        coEvery { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) } coAnswers { delay(1_000) }
    }
    afterTest {
        unmockkObject(EscPosPrinterLan)
        Dispatchers.resetMain()
    }

    "money: paying the exact amount with cents is accepted" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 1.10))
        till.viewModel.addToCart(line("b", 2.20))
        till.viewModel.showCheckout()
        till.viewModel.addCustomAmount("3.30")
        till.settle()

        till.state.cartTotal shouldBe 3.30
        till.viewModel.isCompletarOrdenEnabled() shouldBe true
    }

    "money: paying a part needs a name and saves what is owed" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 100.0))
        till.viewModel.showCheckout()
        till.viewModel.setSplit(mapOf(PaymentMethod.CASH to 20.0, PaymentMethod.CARD to 30.0))
        till.settle()
        till.viewModel.isCompletarOrdenEnabled() shouldBe false
        till.viewModel.updateCustomerName("Jaime")
        till.settle()
        till.viewModel.isCompletarOrdenEnabled() shouldBe true
        val order = slot<OrderEntity>()
        val payments = slot<List<Payment>>()
        coEvery { till.orders.persistOrder(capture(order), any(), any(), any(), any(), any(), capture(payments)) } returns Unit

        till.viewModel.confirmPayment()
        till.settle()

        order.captured.status shouldBe com.example.puntodeventa.data.model.STATUS_PAY_LATER
        order.captured.totalAmount shouldBe 100.0
        payments.captured shouldBe listOf(Payment(PaymentMethod.CASH, 20.0), Payment(PaymentMethod.CARD, 30.0))
    }

    "money: a discount lowers what is charged and is saved with each line" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 60.0))
        till.viewModel.addToCart(line("b", 40.0))
        till.viewModel.showCheckout()
        till.viewModel.setDiscount(ManualDiscount(10.0, true))
        till.settle()
        till.state.cartTotal shouldBe 90.0
        till.viewModel.addCustomAmount("90")
        val order = slot<OrderEntity>()
        val items = slot<List<OrderItemEntity>>()
        coEvery { till.orders.persistOrder(capture(order), capture(items), any(), any(), any(), any(), any()) } returns Unit

        till.viewModel.confirmPayment()
        till.settle()

        order.captured.totalAmount shouldBe 90.0
        order.captured.discount shouldBe 10.0
        items.captured.map { it.discount } shouldBe listOf(6.0, 4.0)
    }

    "money: a non numeric amount is never counted as cash" {
        val till = Till(dispatcher)
        till.viewModel.addCustomAmount("NaN")
        till.viewModel.addCustomAmount("Infinity")
        till.settle()

        till.state.checkoutState.cashReceived shouldBe 0.0
    }

    "payment: tapping pay twice prints and saves one sale" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 10.0))
        till.viewModel.showCheckout()
        till.viewModel.addCustomAmount("10")

        till.viewModel.confirmPayment()
        till.viewModel.confirmPayment()
        till.settle()

        coVerify(exactly = 1) { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { till.orders.persistOrder(any(), any(), any(), any(), any(), any()) }
    }

    "payment: nothing is sold while the cash is not enough" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 100.0))
        till.viewModel.showCheckout()
        till.viewModel.addCustomAmount("20")

        till.viewModel.confirmPayment()
        till.settle()

        coVerify(exactly = 0) { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) }
    }

    "payment: the sale cannot be abandoned or altered while it is printing" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 10.0))
        till.viewModel.showCheckout()
        till.viewModel.addCustomAmount("10")
        till.viewModel.confirmPayment()
        dispatcher.scheduler.advanceTimeBy(100)

        till.viewModel.hideCheckout()
        till.viewModel.addToCart(line("late", 50.0))
        till.viewModel.clearCashReceived()
        dispatcher.scheduler.runCurrent()

        till.state.isCheckoutVisible shouldBe true
        till.state.cartItems.size shouldBe 1
        till.state.checkoutState.cashReceived shouldBe 10.0
        till.settle()
    }

    "payment: a database failure does not leave the screen stuck on printing" {
        val till = Till(dispatcher)
        coEvery { till.orders.getOrderCount() } throws IllegalStateException("db")
        till.viewModel.addToCart(line("a", 10.0))
        till.viewModel.showCheckout()
        till.viewModel.addCustomAmount("10")

        till.viewModel.confirmPayment()
        till.settle()

        till.state.checkoutState.isPrinting shouldBe false
        till.state.cartItems.size shouldBe 1
    }

    "cart: removing the last product leaves no separator behind" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 10.0))
        till.viewModel.toggleDivider()
        till.viewModel.addToCart(line("b", 10.0))
        till.viewModel.removeFromCart("a")
        till.viewModel.removeFromCart("b")
        till.settle()

        till.state.cartItems.shouldBeEmpty()
    }

    "cart: switching menu keeps the order and shows the other menu" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 10.0))

        till.viewModel.selectMenu("B")
        till.settle()

        till.state.cartItems.size shouldBe 1
        till.state.products.map { it.name } shouldBe listOf("Item cat-B")
    }

    "catalog: a product without price or with an absurd one is not saved" {
        for (price in listOf("", "99999999999")) {
            val menus = mockk<MenuRepository>()
            every { menus.menuItems } returns flowOf(emptyList())
            val form = NewProductViewModel(mockk(), mockk(), menus, mockk())
            form.selectCategory(Category("c", "Tacos", "m"))
            form.updateName("Taco")
            form.updatePriceText(price)

            form.save()

            form.uiState.value.isSaving shouldBe false
        }
    }

    "reports: the chosen dates are the dates that are queried" {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Mexico_City"))
        try {
            val repo = mockk<OrderRepository>(relaxed = true)
            val start = slot<Long>()
            val end = slot<Long>()
            every { repo.getPeriodSummaryFlow(any(), any()) } returns flowOf(PeriodSummary(0.0, 0, 0))
            every { repo.getTopProductsFlow(any(), any()) } returns flowOf(emptyList())
            every { repo.getRecentOrdersFlow(capture(start), capture(end)) } returns flowOf(emptyList())
            every { repo.getPaymentMethodBreakdownFlow(any(), any()) } returns flowOf(emptyList())
            every { repo.getOrderTotalsFlow(any(), any()) } returns flowOf(emptyList())
            every { repo.getPendingOrdersFlow() } returns flowOf(emptyList())
            every { repo.getProfitFlow(any(), any()) } returns flowOf(com.example.puntodeventa.data.model.ProfitSummary())
            val stats = StatsViewModel(repo)
            CoroutineScope(dispatcher).launch { stats.uiState.collect {} }

            // The Material date picker reports each day as midnight UTC.
            val day = LocalDate.of(2026, 3, 10).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            stats.onDateRangeSelected(pickerToLocal(day), pickerToLocal(day))
            dispatcher.scheduler.advanceUntilIdle()

            val zone = ZoneId.systemDefault()
            Instant.ofEpochMilli(start.captured).atZone(zone).toLocalDateTime().toString() shouldBe "2026-03-10T00:00"
            Instant.ofEpochMilli(end.captured).atZone(zone).toLocalDate() shouldBe LocalDate.of(2026, 3, 10)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    "printing: on 58 mm paper each product keeps its price on the same line" {
        unmockkObject(EscPosPrinterLan)
        val server = ServerSocket(0)
        var received = ""
        val reader = thread {
            server.accept().use { received = String(it.getInputStream().readBytes(), Charsets.ISO_8859_1) }
        }
        val ticket = "-".repeat(48) + "\n" + "2".padEnd(5) + "Taco al pastor".padEnd(30) + "$30.00".padStart(13)

        kotlinx.coroutines.runBlocking {
            EscPosPrinterLan.printTicket("127.0.0.1", ticket, server.localPort, 58, false)
        }
        reader.join(5_000)
        server.close()

        val printed = received.split('\n').filter { it.isNotBlank() }
        printed.any { it.contains("Taco al pastor") && it.contains("$30.00") } shouldBe true
        printed.all { it.filter { c -> c >= ' ' }.length <= 34 } shouldBe true
    }

    // ── Edge cases added with the fixes ─────────────────────────────────────

    "money: typed decimals are kept to the cent and taking bills back stays exact" {
        val till = Till(dispatcher)
        till.viewModel.addCustomAmount("0.1")
        till.viewModel.addCustomAmount("0.2")
        till.viewModel.addDenomination(20)
        till.viewModel.removeDenomination(20)
        till.viewModel.addCustomAmount("0.004")
        till.settle()

        till.state.checkoutState.cashReceived shouldBe 0.3
    }

    "payment: after a failed print the sale can be retried once and is saved once" {
        val till = Till(dispatcher)
        var fail = true
        coEvery { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) } coAnswers {
            if (fail) throw java.io.IOException("sin papel")
        }
        till.viewModel.addToCart(line("a", 10.0))
        till.viewModel.showCheckout()
        till.viewModel.addCustomAmount("10")
        till.viewModel.confirmPayment()
        till.settle()
        till.state.checkoutState.isPrinting shouldBe false
        coVerify(exactly = 0) { till.orders.persistOrder(any(), any(), any(), any(), any(), any()) }

        fail = false
        till.viewModel.confirmPayment()
        till.settle()

        coVerify(exactly = 1) { till.orders.persistOrder(any(), any(), any(), any(), any(), any()) }
        till.state.cartItems.shouldBeEmpty()
    }

    "payment: a card sale needs no cash, an empty or separator only order is never sold" {
        val till = Till(dispatcher)
        till.viewModel.addDivider()
        till.viewModel.confirmPayment()
        till.settle()
        coVerify(exactly = 0) { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) }

        till.viewModel.addToCart(line("a", 10.0))
        till.viewModel.showCheckout()
        till.viewModel.selectPaymentMethod(com.example.puntodeventa.data.model.PaymentMethod.CARD)
        till.viewModel.confirmPayment()
        till.settle()

        coVerify(exactly = 1) { till.orders.persistOrder(any(), any(), any(), any(), any(), any()) }
    }

    "cart: quantities stay between 1 and 999 however fast they are tapped" {
        val till = Till(dispatcher)
        till.viewModel.addToCart(line("a", 0.1))
        repeat(1_050) { till.viewModel.changeQuantity("a", 1) }
        till.settle()
        till.state.cartItems.single().quantity shouldBe 999.0
        till.state.cartTotal shouldBe 99.9

        repeat(1_050) { till.viewModel.changeQuantity("a", -1) }
        till.viewModel.changeQuantity("a", -1000)
        till.settle()
        till.state.cartItems.single().quantity shouldBe 1.0
        till.state.cartTotal shouldBe 0.1
    }

    "catalog: zero is accepted on purpose" {
        val menus = mockk<MenuRepository>()
        every { menus.menuItems } returns flowOf(emptyList())
        val form = NewProductViewModel(mockk(), mockk(), menus, mockk())
        form.selectCategory(Category("c", "Tacos", "m"))
        form.updateName("Cortesia")
        form.updatePriceText("0")

        form.save()

        form.uiState.value.priceError shouldBe null
    }

    "reports: a chosen day survives the round trip to the picker in any time zone" {
        for (name in listOf("America/Mexico_City", "UTC", "Asia/Tokyo", "Pacific/Auckland")) {
            val zone = ZoneId.of(name)
            val day = LocalDate.of(2026, 3, 10).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val local = pickerToLocal(day, zone)

            Instant.ofEpochMilli(local).atZone(zone).toLocalDate() shouldBe LocalDate.of(2026, 3, 10)
            localToPicker(local, zone) shouldBe day
            localToPicker(local + 86_399_999, zone) shouldBe day
        }
    }

    "printing: a whole ticket fits 58 mm paper without losing amounts or words" {
        unmockkObject(EscPosPrinterLan)
        val items = listOf(
            TicketLineItem(2.0, "Hamburguesa doble con queso y tocino", 1234.5, listOf("Sin cebolla"), "bien cocida y la salsa aparte por favor"),
            TicketLineItem(1.0, "Agua", 20.0)
        )
        val ticket = TicketFormatter.formatClientTicket("007", "13/12/2026 10:00", "Ana", "Pagado", items, 1254.5, 1500.0, 245.5)
        val server = ServerSocket(0)
        var received = ""
        val reader = thread {
            server.accept().use { received = String(it.getInputStream().readBytes(), Charsets.ISO_8859_1) }
        }
        kotlinx.coroutines.runBlocking {
            EscPosPrinterLan.printTicket("127.0.0.1", ticket, server.localPort, 58, false)
        }
        reader.join(5_000)
        server.close()

        val commands = Regex("\u001B@|\u001B[a!].", RegexOption.DOT_MATCHES_ALL)
        val printed = received.replace(commands, "").split('\n').filter { it.isNotBlank() }
        printed.filter { it.length > 32 }.shouldBeEmpty()
        val all = printed.joinToString(" ")
        for (piece in listOf("$1234.50", "$20.00", "$1254.50", "$1500.00", "$245.50", "queso", "favor", "Gracias por su compra")) {
            io.kotest.assertions.withClue("$piece en: $all") { (piece in all) shouldBe true }
        }
        printed.any { it.startsWith("Total:") && it.endsWith("$1254.50") } shouldBe true
    }
})
