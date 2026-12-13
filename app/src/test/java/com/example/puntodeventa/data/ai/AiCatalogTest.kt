package com.example.puntodeventa.data.ai

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class AiCatalogTest : FunSpec({

    test("reads products and keeps unknown prices empty") {
        val body = """{"candidates":[{"content":{"parts":[{"text":"{\"products\":[{\"category\":\"Tacos\",\"name\":\"Taco de Pastor\",\"price\":null,\"groups\":[{\"name\":\"Salsa\",\"selectionType\":\"single_option\",\"options\":[{\"name\":\"Verde\",\"extraPrice\":null}]}]}]}"}]}}]}"""

        val draft = applyChanges(emptyList(), emptyList(), AiCatalogProtocol.parseResponse(body)).single()

        draft.price shouldBe ""
        draft.isComplete shouldBe false
        draft.groups.single().multiple shouldBe false
        draft.copy(price = "18,50").isComplete shouldBe true
    }

    val taco = ExistingProduct(
        "id-1",
        DraftProduct(
            true, false, "Tacos", "🌮", "Taco de Bistec", "Con cebolla", "16",
            listOf(DraftGroup("Extras", true, listOf(DraftOption("Cebolla", "0"))))
        )
    )

    test("a repeated product without reference is left unchecked") {
        val drafts = applyChanges(emptyList(), listOf(taco), listOf(AiProduct(category = "tacos", name = " taco de bistec ")))

        drafts.single().alreadyExists shouldBe true
        drafts.single().include shouldBe false
    }

    test("changes an existing product and keeps what was not mentioned") {
        val change = AiProduct(
            ref = "E1",
            groups = listOf(AiGroup("Extras", "multiple_checkboxes", listOf(AiOption("Queso", 5.0))))
        )

        val draft = applyChanges(emptyList(), listOf(taco), listOf(change)).single()

        draft.existingId shouldBe "id-1"
        draft.price shouldBe "16"
        draft.description shouldBe "Con cebolla"
        describeChanges(draft.before!!, draft) shouldBe listOf("Quita Extras: Cebolla", "Agrega Extras: Queso (+5)")
    }

    test("a follow up edits the pending draft instead of duplicating it") {
        val first = applyChanges(emptyList(), emptyList(), listOf(AiProduct(category = "Bebidas", name = "Agua")))
        val second = applyChanges(first, emptyList(), listOf(AiProduct(ref = "D1", price = 10.0)))

        second.single().name shouldBe "Agua"
        second.single().price shouldBe "10"
    }

    test("a product returned without changes is not listed") {
        applyChanges(emptyList(), listOf(taco), listOf(AiProduct(ref = "E1"))) shouldBe emptyList()
    }

    test("pending modifications are not sent twice") {
        val drafts = applyChanges(emptyList(), listOf(taco), listOf(AiProduct(ref = "E1", price = 18.0)))

        promptProducts(drafts, listOf(taco)).map { it.ref } shouldBe listOf("D1")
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

    test("deletions are proposed and can be taken back") {
        val answer = AiCatalogProtocol.parseProducts(
            """{"products":[{"ref":"E1","delete":true},{"category":"Bebidas","delete":true}]}"""
        )

        val drafts = applyChanges(emptyList(), listOf(taco), answer)

        drafts.map { it.delete } shouldBe listOf(true, true)
        drafts[0].existingId shouldBe "id-1"
        drafts[0].isComplete shouldBe true
        drafts[1].deletesCategory shouldBe true
        applyChanges(drafts, listOf(taco), listOf(AiProduct(ref = "D2", delete = false))).size shouldBe 1
    }

    test("deactivating a product shows as a change") {
        val draft = applyChanges(emptyList(), listOf(taco), listOf(AiProduct(ref = "E1", active = false))).single()

        describeChanges(draft.before!!, draft) shouldBe listOf("Se desactiva")
    }
})
