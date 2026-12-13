package com.example.puntodeventa.ui.stats

import com.example.puntodeventa.data.model.PaymentMethod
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

    "charging a pending order stores how it was paid" {
        val repo = repository()

        StatsViewModel(repo).markPaid("order-1", PaymentMethod.CARD)

        coVerify(exactly = 1) { repo.markPaid("order-1", PaymentMethod.CARD) }
    }
})