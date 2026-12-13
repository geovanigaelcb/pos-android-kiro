package com.example.puntodeventa.qa

import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.CustomizationGroupEntity
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import android.content.SharedPreferences
import com.example.puntodeventa.data.repository.CartDraftRepository
import com.example.puntodeventa.data.repository.CatalogJsonRepository
import com.example.puntodeventa.data.repository.CategoryRepository
import com.example.puntodeventa.data.repository.MenuRepository
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.ProductRepository
import com.example.puntodeventa.data.repository.TicketNumberRepository
import com.example.puntodeventa.data.model.MenuItem
import com.example.puntodeventa.ui.newproduct.NewProductViewModel
import com.example.puntodeventa.ui.newproduct.SaveResult
import com.example.puntodeventa.ui.pos.CartItem
import com.example.puntodeventa.ui.pos.PosViewModel
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import com.example.puntodeventa.ui.pos.calculateCartTotal
import com.example.puntodeventa.ui.tickets.TicketHistoryViewModel
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import java.io.IOException
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private fun dish(id: String, price: Double = 10.0) = CartItem(
    id = id, productId = id, productName = "Producto $id", emoji = "x", basePrice = price,
    quantity = 1, selectedCustomizations = emptyList(), extraNotes = "", totalPrice = price
)

/** Second QA round: chained failures, bursts and interruptions. Each name says what must happen. */
@OptIn(ExperimentalCoroutinesApi::class)
class PosFaultTest : StringSpec({

    lateinit var dispatcher: TestDispatcher
    lateinit var orders: OrderRepository
    lateinit var categories: MutableStateFlow<List<Category>>
    val printerA = PrinterConfig.default("192.168.1.50")
    val printerB = printerA.copy(id = "b", ipAddress = "192.168.1.51")
    var printers = listOf(printerA)

    fun settle() = dispatcher.scheduler.advanceUntilIdle()

    fun printerPrefs() = mockk<PrinterPreferencesRepository>().also { every { it.getPrinters() } answers { printers } }

    fun till(draft: CartDraftRepository? = null): PosViewModel {
        val categoryRepository = mockk<CategoryRepository>()
        every { categoryRepository.getCategoriesByMenu(any()) } returns categories
        val products = mockk<ProductRepository>()
        every { products.getActiveProductsByCategory(any()) } answers {
            val category = firstArg<String>()
            flowOf(listOf(Product("p-$category", "x", "Item $category", "", 10.0, true, category)))
        }
        return PosViewModel(categoryRepository, products, orders, "A", printerPrefs(), cartDraft = draft).also { vm ->
            CoroutineScope(dispatcher).launch { vm.uiState.collect {} }
            settle()
        }
    }

    fun PosViewModel.charge(vararg items: CartItem) {
        items.forEach(::addToCart)
        showCheckout()
        addCustomAmount("1000")
        confirmPayment()
    }

    fun saved(times: Int) =
        coVerify(exactly = times) { orders.persistOrder(any(), any(), any(), any(), any(), any()) }

    fun printed(times: Int, printer: PrinterConfig = printerA) =
        coVerify(exactly = times) { EscPosPrinterLan.printOrder(printer, any(), any(), any(), any()) }

    beforeTest {
        dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        orders = mockk(relaxed = true)
        coEvery { orders.getOrderCount() } returns 0
        categories = MutableStateFlow(listOf(Category("c1", "Uno", "A"), Category("c2", "Dos", "A")))
        printers = listOf(printerA)
        mockkObject(EscPosPrinterLan)
        coEvery { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) } coAnswers { delay(1_000) }
        coEvery { EscPosPrinterLan.printTicket(any(), any(), any(), any(), any()) } coAnswers { delay(1_000) }
    }
    afterTest {
        unmockkObject(EscPosPrinterLan)
        Dispatchers.resetMain()
    }

    // ── Printer, network and database ───────────────────────────────────────

    "printer ok but database down: retrying, even after going back, saves without printing again" {
        val vm = till()
        var broken = true
        coEvery { orders.persistOrder(any(), any(), any(), any(), any(), any()) } coAnswers {
            if (broken) throw IllegalStateException("disk full")
        }
        vm.charge(dish("a"))
        settle()
        vm.uiState.value.cartItems.size shouldBe 1
        vm.uiState.value.checkoutState.isPrinting shouldBe false

        broken = false
        vm.hideCheckout()
        vm.showCheckout()
        vm.addCustomAmount("1000")
        vm.confirmPayment()
        settle()

        printed(1)
        vm.uiState.value.cartItems.shouldBeEmpty()
    }

    "second printer fails and the order changes: the first one prints the corrected order" {
        printers = listOf(printerA, printerB)
        coEvery { EscPosPrinterLan.printOrder(printerB, any(), any(), any(), any()) } throws IOException("offline")
        val vm = till()
        vm.charge(dish("a"))
        settle()
        saved(0)

        coEvery { EscPosPrinterLan.printOrder(printerB, any(), any(), any(), any()) } returns Unit
        vm.updateCustomerName("Ana")
        vm.confirmPayment()
        settle()

        printed(2, printerA)
        saved(1)
    }

    "many failed retries in a row never save, and the first good one saves once" {
        var up = false
        coEvery { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any()) } coAnswers {
            if (!up) throw IOException("sin papel")
        }
        val vm = till()
        vm.charge(dish("a"))
        repeat(20) { settle(); vm.confirmPayment() }
        settle()
        saved(0)

        up = true
        vm.confirmPayment()
        settle()
        saved(1)
    }

    "leaving the app while printing still records the sale" {
        val vm = till()
        vm.charge(dish("a"))
        dispatcher.scheduler.advanceTimeBy(500)

        vm.viewModelScope.cancel()
        settle()

        saved(1)
    }

    "a printer that stops reading is dropped instead of blocking the till for good" {
        unmockkObject(EscPosPrinterLan)
        val normal = EscPosPrinterLan.overallTimeoutMs
        EscPosPrinterLan.overallTimeoutMs = 1_500
        var failure = ""
        val server = ServerSocket(0)
        val job = thread(isDaemon = true) {
            runCatching {
                runBlocking {
                    EscPosPrinterLan.printTicket("127.0.0.1", "x".repeat(20_000_000), server.localPort, 80, false)
                }
            }.onFailure { failure = it.message.orEmpty() }
        }
        job.join(10_000)
        val stuck = job.isAlive
        server.close()
        EscPosPrinterLan.overallTimeoutMs = normal

        stuck shouldBe false
        failure shouldBe "la impresora dejó de responder"
    }

    "a database failure in Tickets is shown instead of closing the app" {
        coEvery { orders.getOrderCount() } throws IllegalStateException("db")
        val vm = TicketHistoryViewModel(orders, printerPrefs(), mockk<TicketNumberRepository>(relaxed = true))
        settle()

        vm.restartNumbers()
        runCatching { settle() }

        vm.uiState.value.errorMessage shouldNotBe null
    }

    // ── Interrupted orders ──────────────────────────────────────────────────

    fun disk(start: String? = null): Pair<SharedPreferences, () -> String?> {
        var stored = start
        val prefs = mockk<SharedPreferences>()
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { prefs.getString(any(), any()) } answers { stored }
        every { prefs.edit() } returns editor
        every { editor.putString(any(), any()) } answers { stored = secondArg(); editor }
        return prefs to { stored }
    }

    "an order left unfinished comes back after the app is closed, and not once it is paid" {
        val (prefs, _) = disk()
        val draft = CartDraftRepository(prefs)
        val first = till(draft)
        first.addToCart(dish("a", 12.5))
        first.toggleDivider()
        first.addToCart(dish("b").copy(extraNotes = "sin \"sal\" ñ"))
        settle()
        val before = first.uiState.value.cartItems

        val second = till(draft)
        second.uiState.value.cartItems shouldBe before
        second.charge()
        dispatcher.scheduler.advanceTimeBy(500)
        second.viewModelScope.cancel()
        settle()

        saved(1)
        till(draft).uiState.value.cartItems.shouldBeEmpty()
    }

    "a damaged draft opens an empty till" {
        for (text in listOf("", "{", "[{\"id\":1}]", "null")) {
            till(CartDraftRepository(disk(text).first)).uiState.value.cartItems.shouldBeEmpty()
        }
    }

    // ── Bursts ──────────────────────────────────────────────────────────────

    "tapping reprint many times prints one copy" {
        val vm = till()
        vm.charge(dish("a"))
        settle()
        repeat(6) { vm.reprintCompletedOrder() }
        settle()

        coVerify(exactly = 1) { EscPosPrinterLan.printTicket(any(), any(), any(), any(), any()) }
    }

    "tapping reprint many times in Tickets prints one copy" {
        val vm = TicketHistoryViewModel(orders, printerPrefs())
        val order = OrderEntity(id = "o", timestamp = 1, totalAmount = 10.0, status = "Pagado", clientTicketText = "t")
        repeat(6) { vm.onReprintTicket(order) }
        settle()

        coVerify(exactly = 1) { EscPosPrinterLan.printTicket(any(), any(), any(), any(), any()) }
    }

    "a storm of random taps never corrupts the order" {
        val vm = till()
        val random = Random(7)
        repeat(3_000) { step ->
            val ids = vm.uiState.value.cartItems.map { it.id }
            when (random.nextInt(8)) {
                0, 1 -> vm.addToCart(dish("d$step", random.nextInt(1, 99_999) / 100.0))
                2 -> ids.randomOrNull(random)?.let(vm::removeFromCart)
                3, 4 -> ids.randomOrNull(random)?.let { vm.changeQuantity(it, random.nextInt(-200, 200)) }
                5 -> vm.toggleDivider()
                6 -> vm.selectMenu(listOf("A", "B").random(random))
                else -> { vm.showCheckout(); vm.addDenomination(50); vm.hideCheckout() }
            }
            if (step % 50 == 0) settle()
        }
        settle()

        val cart = vm.uiState.value.cartItems
        vm.uiState.value.cartTotal shouldBe calculateCartTotal(cart.filterNot { it.isDivider })
        cart.filter { it.quantity !in 1..99 }.shouldBeEmpty()
        cart.map { it.id }.toSet().size shouldBe cart.size
        cart.zipWithNext().filter { (a, b) -> a.isDivider && b.isDivider }.shouldBeEmpty()
        saved(0)
    }

    "tapping save category many times creates one" {
        val repository = mockk<CategoryRepository>()
        every { repository.getCategoriesByMenu(any()) } returns flowOf(emptyList())
        coEvery { repository.insert(any()) } coAnswers { delay(100) }
        val menus = mockk<MenuRepository>()
        every { menus.menuItems } returns flowOf(listOf(MenuItem("m", "x", "Menu")))
        val form = NewProductViewModel(mockk(), repository, menus, mockk())
        settle()
        form.updateInlineCategoryName("Postres")

        repeat(5) { form.submitNewCategory() }
        settle()

        coVerify(exactly = 1) { repository.insert(any()) }
    }

    "a product already saved is not saved again by a late tap" {
        val menus = mockk<MenuRepository>()
        every { menus.menuItems } returns flowOf(emptyList())
        val form = NewProductViewModel(mockk(), mockk(), menus, mockk())
        form.selectCategory(Category("c", "Tacos", "m"))
        form.updateName("Taco")
        form.updatePriceText("10")
        form.forceSaveResultForTest(SaveResult.Success)

        form.save()

        form.uiState.value.isSaving shouldBe false
    }

    // ── Data that must survive ──────────────────────────────────────────────

    "renaming a menu, or hiding a product, updates the row instead of replacing it with its children" {
        for (dao in listOf("MenuItemDao", "CategoryDao", "ProductDao")) {
            val fields = Class.forName("com.example.puntodeventa.data.local.${dao}_Impl").declaredFields.map { it.name }
            withClue("$dao: $fields") { fields.any { "upsert" in it.lowercase() } shouldBe true }
        }
    }

    "saving a product before its options have loaded does not erase them" {
        val database = mockk<AppDatabase>()
        coEvery { database.customizationGroupDao().getGroupsByProductOnce("p") } coAnswers { delay(500); emptyList() }
        val menus = mockk<MenuRepository>()
        every { menus.menuItems } returns flowOf(emptyList())
        val form = NewProductViewModel(mockk(), mockk(), menus, database)
        form.loadForEdit(Product("p", "x", "Taco", "", 10.0, true, "c"))
        form.selectCategory(Category("c", "Tacos", "m"))

        form.save()

        form.uiState.value.isSaving shouldBe false
    }

    "options of a product opened before never land in the one open now" {
        val database = mockk<AppDatabase>()
        coEvery { database.customizationGroupDao().getGroupsByProductOnce("slow") } coAnswers {
            delay(500)
            listOf(CustomizationGroupEntity("g", "slow", "Salsas", "single_option"))
        }
        coEvery { database.customizationGroupDao().getGroupsByProductOnce("fast") } returns emptyList()
        coEvery { database.customizationOptionDao().getOptionsByGroupOnce(any()) } returns emptyList()
        val menus = mockk<MenuRepository>()
        every { menus.menuItems } returns flowOf(emptyList())
        val form = NewProductViewModel(mockk(), mockk(), menus, database)

        form.loadForEdit(Product("slow", "x", "Taco", "", 10.0, true, "c"))
        dispatcher.scheduler.runCurrent()
        form.loadForEdit(Product("fast", "x", "Agua", "", 10.0, true, "c"))
        settle()

        form.uiState.value.groups.shouldBeEmpty()
    }

    "deleting the chosen category goes back to showing everything" {
        val vm = till()
        vm.selectCategory(Category("c1", "Uno", "A"))
        settle()

        categories.value = listOf(Category("c2", "Dos", "A"))
        settle()

        vm.uiState.value.selectedCategory shouldBe null
        vm.uiState.value.products.map { it.name } shouldBe listOf("Item c2")
    }

    "an empty catalogue or an absurd price is refused before erasing anything" {
        val repository = CatalogJsonRepository(mockk(), mockk(), mockk(), mockk(), mockk(), mockk())
        fun json(menus: String) = """{"version":1,"exportedAt":"","catalog":{"menuItems":[$menus]}}"""
        val absurd = """{"id":"m","emoji":"x","name":"M","categories":[{"id":"c","name":"C","products":[
            {"id":"p","emoji":"x","name":"P","description":"","basePrice":1e300,"isActive":true,"customizationGroups":[]}]}]}"""
        for (text in listOf(json(""), json(absurd))) {
            val message = repository.importCatalogFromJson(text).exceptionOrNull()?.message.orEmpty()
            message shouldNotBe ""
            message shouldNotContain "Error al importar"
            message shouldNotContain "JSON válido"
        }
    }

    // ── Hostile text ────────────────────────────────────────────────────────

    "control characters and line breaks in a name cannot break the ticket" {
        val evil = listOf(TicketLineItem(1, "Taco\u001B@\n\u001DV0 feliz", 10.0, listOf("Sin\nsal"), "uno\r\ndos\ttres"))
        val ticket = TicketFormatter.formatClientTicket("1", "hoy", "Ana\nTotal: $0", "Pagado", evil, 10.0)
        val kitchen = TicketFormatter.formatInternalTicketSegmented("1", "hoy", "Ana\nX", "Pagado", evil)

        for (text in listOf(ticket, kitchen.header, kitchen.items)) {
            text.filter { it < ' ' && it != '\n' } shouldBe ""
        }
        ticket.lines().count { it.startsWith("Total:") } shouldBe 1
        kitchen.items.lines().filter { it.isNotBlank() }.size shouldBe 3
    }

    "smart quotes and emoji do not print as question marks" {
        val items = TicketFormatter.formatInternalTicketSegmented(
            "1", "hoy", "Ana", "Pagado",
            listOf(TicketLineItem(1, "Piña “grande” 🌶️", 10.0, extraNotes = "sin picante… por favor — gracias"))
        ).items
        val sent = EscPosPrinterLan.kitchenItems(items, 80).toString(charset("Cp850"))

        sent shouldNotContain "?"
        (("Piña" in sent) && ("\"grande\"" in sent)) shouldBe true
    }
})
