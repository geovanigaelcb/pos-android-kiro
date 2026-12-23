package com.example.puntodeventa.qa

import com.example.puntodeventa.data.model.IfPrinterFails
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.PrintOptions
import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.TicketResult
import com.example.puntodeventa.data.model.WhenCharging
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.CategoryRepository
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.ProductRepository
import com.example.puntodeventa.data.repository.SaleOptionsRepository
import com.example.puntodeventa.ui.pos.CartItem
import com.example.puntodeventa.ui.pos.PosViewModel
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import java.io.IOException
import java.net.ServerSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** With or without ticket, and a printer that does not answer. (spec 28) */
@OptIn(ExperimentalCoroutinesApi::class)
class PrintOptionsTest : StringSpec({

    lateinit var dispatcher: TestDispatcher
    lateinit var orders: OrderRepository
    var broken = emptySet<String>()
    val sent = mutableListOf<String>()

    fun till(options: PrintOptions, vararg ids: String = arrayOf("a")): PosViewModel {
        val categories = mockk<CategoryRepository> { every { getCategoriesByMenu(any()) } returns flowOf(emptyList()) }
        val products = mockk<ProductRepository> { every { getActiveProductsByCategory(any()) } returns flowOf(emptyList()) }
        val printers = mockk<PrinterPreferencesRepository> {
            every { getPrinters() } returns ids.map { PrinterConfig.default("10.0.0.1").copy(id = it) }
        }
        val settings = mockk<SaleOptionsRepository> {
            every { printing } returns options
            every { services } returns emptyList()
        }
        return PosViewModel(categories, products, orders, "A", printers, saleOptions = settings).apply {
            addToCart(CartItem("x", "p", "Taco", "", 20.0, 1.0, emptyList(), "", 20.0))
            showCheckout()
            selectPaymentMethod(PaymentMethod.CARD)
        }
    }
    fun settle() = dispatcher.scheduler.advanceUntilIdle()
    fun saved(times: Int) =
        coVerify(exactly = times) { orders.persistOrder(any(), any(), any(), any(), any(), any(), any()) }

    beforeTest {
        dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        orders = mockk(relaxed = true)
        broken = emptySet()
        sent.clear()
        mockkObject(EscPosPrinterLan)
        coEvery { EscPosPrinterLan.printOrder(any(), any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers {
            val id = firstArg<PrinterConfig>().id
            if (id in broken) throw IOException("apagada")
            sent += id
        }
    }
    afterTest {
        unmockkObject(EscPosPrinterLan)
        Dispatchers.resetMain()
    }

    "never printing saves the sale even with no printers" {
        val vm = till(PrintOptions(whenCharging = WhenCharging.NEVER), ids = emptyArray())
        vm.confirmPayment(); settle()
        saved(1)
        sent.size shouldBe 0
        vm.completedOrder.value?.ticket shouldBe TicketResult.NONE
    }

    "the cashier can charge without ticket" {
        val vm = till(PrintOptions(whenCharging = WhenCharging.ASK))
        vm.confirmPayment(withTicket = false); settle()
        saved(1)
        sent.size shouldBe 0
    }

    "waiting for the printer does not save until it prints" {
        broken = setOf("a")
        val vm = till(PrintOptions())
        vm.confirmPayment(); settle()
        saved(0)
        broken = emptySet()
        vm.confirmPayment(); settle()
        saved(1)
        vm.completedOrder.value?.ticket shouldBe TicketResult.PRINTED
    }

    "asking keeps the sale until the cashier decides" {
        broken = setOf("a")
        val vm = till(PrintOptions(ifFails = IfPrinterFails.ASK))
        vm.confirmPayment(); settle()
        saved(0)
        vm.printProblem.value shouldBe "apagada"
        vm.confirmPayment(withTicket = false); settle()
        saved(1)
        vm.printProblem.value shouldBe null
    }

    "skipping saves once, tells it and prints later only what was missing" {
        broken = setOf("a")
        val vm = till(PrintOptions(ifFails = IfPrinterFails.SKIP), "a", "b")
        vm.confirmPayment(); settle()
        saved(1)
        sent shouldBe listOf("b")
        vm.completedOrder.value?.ticket shouldBe TicketResult.FAILED

        vm.reprintCompletedOrder(); settle()
        vm.completedOrder.value?.ticket shouldBe TicketResult.FAILED

        broken = emptySet()
        vm.reprintCompletedOrder(); settle()
        sent shouldBe listOf("b", "a")
        vm.completedOrder.value?.ticket shouldBe TicketResult.PRINTED
        saved(1)
    }

    "only the chosen ticket reaches the printer" {
        unmockkObject(EscPosPrinterLan)
        val job = ServerSocket(0).use { server ->
            val received = async(Dispatchers.IO) { server.accept().use { it.getInputStream().readBytes() } }
            EscPosPrinterLan.printOrder(
                PrinterConfig.default("127.0.0.1").copy(port = server.localPort), "CLIENTE", "COCINA", "1 x Taco", "FIN", client = false
            )
            received.await().toString(Charsets.ISO_8859_1)
        }
        ("CLIENTE" in job) shouldBe false
        ("COCINA" in job) shouldBe true
    }
})
