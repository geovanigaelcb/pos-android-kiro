package com.example.puntodeventa.data.repository

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class QuickNotesTest : FunSpec({
    test("adds a clean note once") {
        withNote(emptyList(), "  Sin,  hielo ") shouldBe listOf("Sin hielo")
        withNote(listOf("Sin hielo"), "sin hielo") shouldBe listOf("Sin hielo")
        withNote(listOf("Sin hielo"), "   ") shouldBe listOf("Sin hielo")
    }

    test("a product offers the notes of its section and its own") {
        val notes = listOf(
            QuickNote("tacos", "Bien dorado"), QuickNote("pastor", "Con piña"),
            QuickNote("bebidas", "Sin hielo"), QuickNote("pastor", "bien dorado")
        )
        notesFor(notes, "tacos", "pastor") shouldBe listOf("Bien dorado", "Con piña")
        notesFor(notes, "tacos", "bistec") shouldBe listOf("Bien dorado")
    }

    test("changes a note in its place") {
        withNote(listOf("A", "B", "C"), "Bien dorado", replacing = "B") shouldBe listOf("A", "Bien dorado", "C")
        withNote(listOf("A", "B"), "A", replacing = "B") shouldBe listOf("A", "B")
    }
})
