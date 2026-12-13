package com.example.puntodeventa.ui.pos

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class CashMathTest : FunSpec({
    test("change uses as few bills and coins as possible") {
        changePieces(34.0) shouldBe listOf(20 to 1, 10 to 1, 2 to 2)
        changePieces(0.0) shouldBe emptyList()
        changePieces(186.5) shouldBe listOf(100 to 1, 50 to 1, 20 to 1, 10 to 1, 5 to 1, 1 to 1)
    }

    test("typed amounts accept cents and reject anything else") {
        typedAmount("200") shouldBe 200.0
        typedAmount("35,50") shouldBe 35.5
        typedAmount("") shouldBe null
        typedAmount("0") shouldBe null
        typedAmount("1.2.3") shouldBe null
    }

    test("received money keeps every bill and coin separate") {
        receivedPieces(mapOf(5 to 1, 50 to 2)) shouldBe listOf(50, 50, 5)
        receivedPieces(emptyMap()) shouldBe emptyList()
    }
})
