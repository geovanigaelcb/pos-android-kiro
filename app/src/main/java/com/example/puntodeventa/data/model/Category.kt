package com.example.puntodeventa.data.model

data class Category(
    val id: String,
    val name: String,
    val associatedMenuId: String,
    val emoji: String = ""
) {
    /** How it is shown: the emoji, if it has one, before the name. */
    val label: String get() = if (emoji.isBlank()) name else "$emoji $name"
}
