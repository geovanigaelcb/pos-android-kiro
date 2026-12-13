package com.example.puntodeventa.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.quickNotesDataStore: DataStore<Preferences> by preferencesDataStore(name = "quick_notes_prefs")

private val NOTES_KEY = stringPreferencesKey("notes")

/** A note written for one section (category id) or for one product (product id). */
data class QuickNote(val targetId: String, val text: String)

/**
 * Adds [note] to the list, or puts it in the place of [replacing].
 * Commas are removed because they separate the notes chosen on an order line.
 */
internal fun withNote(notes: List<String>, note: String, replacing: String? = null): List<String> {
    val clean = note.replace(",", " ").replace(Regex("\\s+"), " ").trim().take(40)
    if (clean.isEmpty() || (clean != replacing && notes.any { it.equals(clean, ignoreCase = true) })) return notes
    return if (replacing != null && replacing in notes) notes.map { if (it == replacing) clean else it }
    else notes + clean
}

/** What a product offers when ordered: its section's notes followed by its own. */
internal fun notesFor(notes: List<QuickNote>, categoryId: String, productId: String): List<String> =
    (notes.filter { it.targetId == categoryId } + notes.filter { it.targetId == productId })
        .map { it.text }
        .distinctBy { it.lowercase() }

/** The quick notes the business wrote in Configuración; empty until someone adds one. */
class QuickNotesRepository(context: Context) {

    private val dataStore = context.applicationContext.quickNotesDataStore

    val notes: Flow<List<QuickNote>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { read(it) }

    suspend fun add(targetId: String, note: String, replacing: String? = null) =
        update(targetId) { withNote(it, note, replacing) }

    suspend fun remove(targetId: String, note: String) = update(targetId) { it - note }

    private suspend fun update(targetId: String, change: (List<String>) -> List<String>) {
        dataStore.edit { preferences ->
            val (own, others) = read(preferences).partition { it.targetId == targetId }
            val updated = others + change(own.map { it.text }).map { QuickNote(targetId, it) }
            preferences[NOTES_KEY] = updated.joinToString("\n") { "${it.targetId}\t${it.text}" }
        }
    }

    private fun read(preferences: Preferences): List<QuickNote> =
        preferences[NOTES_KEY].orEmpty().split("\n").mapNotNull { line ->
            val parts = line.split("\t", limit = 2)
            if (parts.size == 2) QuickNote(parts[0], parts[1]) else null
        }
}
