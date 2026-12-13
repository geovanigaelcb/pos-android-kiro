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

/** The quick notes the business wrote in Configuración; empty until someone adds one. */
class QuickNotesRepository(context: Context) {

    private val dataStore = context.applicationContext.quickNotesDataStore

    val notes: Flow<List<String>> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { read(it) }

    suspend fun add(note: String, replacing: String? = null) = update { withNote(it, note, replacing) }

    suspend fun remove(note: String) = update { it - note }

    private suspend fun update(change: (List<String>) -> List<String>) {
        dataStore.edit { it[NOTES_KEY] = change(read(it)).joinToString("\n") }
    }

    private fun read(preferences: Preferences): List<String> =
        preferences[NOTES_KEY].orEmpty().split("\n").filter { it.isNotBlank() }
}
