package com.example.puntodeventa.ui.common

import java.text.BreakIterator

/** The emojis in [text], each one whole even when it is made of several characters (👨‍🍳, 🇲🇽). */
internal fun emojisIn(text: String): List<String> {
    val letters = BreakIterator.getCharacterInstance()
    letters.setText(text)
    val found = mutableListOf<String>()
    var start = letters.first()
    var end = letters.next()
    while (end != BreakIterator.DONE) {
        val piece = text.substring(start, end)
        if (isEmoji(piece)) found += piece
        start = end
        end = letters.next()
    }
    return found
}

/**
 * What an emoji box holds after typing: only the newest emoji. Letters are ignored, and clearing the
 * box leaves it empty.
 */
internal fun typedEmoji(text: String, current: String): String {
    if (text.isBlank()) return ""
    val emojis = emojisIn(text)
    return emojis.lastOrNull { it != current } ?: emojis.lastOrNull() ?: current
}

private const val FIRST_EMOJI = 0x203C
private const val KEYCAP = 0x20E3

private fun isEmoji(piece: String): Boolean {
    val points = piece.codePoints().toArray()
    if (KEYCAP in points) return true
    return points.first() >= FIRST_EMOJI && points.none { Character.isLetter(it) }
}
