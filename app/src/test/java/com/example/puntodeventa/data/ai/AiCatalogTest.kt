package com.example.puntodeventa.data.ai

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class AiCatalogTest : FunSpec({

    test("reads products and keeps unknown prices empty") {
        val body = """{"candidates":[{"content":{"parts":[{"text":"{\"products\":[{\"category\":\"Tacos\",\"name\":\"Taco de Pastor\",\"price\":null,\"groups\":[{\"name\":\"Salsa\",\"selectionType\":\"single_option\",\"options\":[{\"name\":\"Verde\",\"extraPrice\":null}]}]}]}"}]}}]}"""

        val draft = toDrafts(AiCatalogProtocol.parseResponse(body), emptyMap()).single()

        draft.price shouldBe ""
        draft.isComplete shouldBe false
        draft.groups.single().multiple shouldBe false
        draft.copy(price = "18,50").isComplete shouldBe true
    }

    test("existing products are left unchecked") {
        val drafts = toDrafts(
            listOf(AiProduct(category = "Tacos", name = " taco de bistec ", price = 16.0)),
            mapOf("tacos" to setOf("taco de bistec"))
        )

        drafts.single().alreadyExists shouldBe true
        drafts.single().include shouldBe false
        drafts.single().price shouldBe "16"
    }

    test("negative or unreadable prices are rejected") {
        parsePrice("-1") shouldBe null
        parsePrice("diez") shouldBe null
    }

    test("request carries photos and errors are readable") {
        val request = AiCatalogProtocol.requestBody("tacos", listOf("QUJD"), listOf("Tortas"))

        request.contains("\"inlineData\"") shouldBe true
        request.contains("Tortas") shouldBe true
        AiCatalogProtocol.errorMessage(400, """{"error":{"message":"API key not valid."}}""") shouldBe "La clave de Gemini no es válida"
    }

    test("garbage response fails with a message") {
        shouldThrow<IllegalStateException> { AiCatalogProtocol.parseResponse("""{"candidates":[]}""") }
    }
})
