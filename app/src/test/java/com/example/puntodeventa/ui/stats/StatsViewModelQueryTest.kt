package com.example.puntodeventa.ui.stats

import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.PaymentMethodRevenue
import com.example.puntodeventa.data.model.PeriodSummary
import com.example.puntodeventa.data.repository.OrderRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelQueryTest : StringSpec({

    val dispatcher = UnconfinedTestDispatcher()
    beforeSpec { Dispatchers.setMain(dispatcher) }
    afterSpec { Dispatchers.resetMain() }

    fun repository(): OrderRepository {
        val repo = mockk<OrderRepository>(relaxed = true)
        every { repo.getPeriodSummaryFlow(any(), any()) } returns flowOf(PeriodSummary(0.0, 0, 0))
        every { repo.getTopProductsFlow(any(), any()) } returns flowOf(emptyList())
        every { repo.getRecentOrdersFlow(any(), any()) } returns flowOf(emptyList())
        every { repo.getPaymentMethodBreakdownFlow(any(), any()) } returns flowOf(emptyList())
        every { repo.getOrderTotalsFlow(any(), any()) } returns flowOf(emptyList())
        every { repo.getPendingOrdersFlow() } returns flowOf(emptyList())
        every { repo.getProfitFlow(any(), any()) } returns flowOf(com.example.puntodeventa.data.model.ProfitSummary())
        return repo
    }

    "today is queried up to midnight, so later sales still show up" {
        val repo = repository()
        val end = slot<Long>()
        every { repo.getRecentOrdersFlow(any(), capture(end)) } returns flowOf(emptyList())

        val viewModel = StatsViewModel(repo)
        val collector = CoroutineScope(dispatcher).launch { viewModel.uiState.collect {} }

        val zone = ZoneId.systemDefault()
        val queried = Instant.ofEpochMilli(end.captured).atZone(zone)
        queried.toLocalDate() shouldBe Instant.now().atZone(zone).toLocalDate()
        queried.hour shouldBe 23
        queried.minute shouldBe 59
        collector.cancel()
    }

    "cash, card and transfer always have a total, and they add up to the money received" {
        val repo = repository()
        every { repo.getPeriodSummaryFlow(any(), any()) } returns flowOf(PeriodSummary(250.0, 3, 1))
        every { repo.getPaymentMethodBreakdownFlow(any(), any()) } returns flowOf(
            listOf(PaymentMethodRevenue("EFECTIVO", 150.0, 2), PaymentMethodRevenue("TARJETA", 100.0, 1))
        )
        val viewModel = StatsViewModel(repo)
        val collector = CoroutineScope(dispatcher).launch { viewModel.uiState.collect {} }

        val state = viewModel.uiState.value
        state.paidWith(PaymentMethod.CASH).revenue shouldBe 150.0
        state.paidWith(PaymentMethod.CARD).orderCount shouldBe 1
        state.paidWith(PaymentMethod.TRANSFER).revenue shouldBe 0.0
        PaymentMethod.entries.sumOf { state.paidWith(it).revenue } shouldBe state.totalRevenue
        collector.cancel()
    }

    "the full list brings every order of the chosen period" {
        val repo = repository()
        val month = List(45) { OrderEntity(id = "$it", timestamp = 100L - it, totalAmount = 1.0, status = "Pagado") }
        val start = slot<Long>()
        every { repo.getAllOrdersFlow(capture(start), any()) } returns flowOf(month)
        val viewModel = StatsViewModel(repo)
        viewModel.onFilterChange(TimeFilter.THIS_MONTH)
        val collector = CoroutineScope(dispatcher).launch { viewModel.allOrders.collect {} }

        viewModel.allOrders.value shouldBe month
        Instant.ofEpochMilli(start.captured).atZone(ZoneId.systemDefault()).dayOfMonth shouldBe 1
        collector.cancel()
    }

    "charging a pending order stores how it was paid" {
        val repo = repository()

        StatsViewModel(repo).markPaid("order-1", PaymentMethod.CARD)

        coVerify(exactly = 1) { repo.markPaid("order-1", PaymentMethod.CARD) }
    }
})