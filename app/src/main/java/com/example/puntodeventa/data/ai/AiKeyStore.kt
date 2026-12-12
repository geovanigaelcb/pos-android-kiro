package com.example.puntodeventa.data.ai

import android.content.Context

/** The user's own Gemini key, kept in app-private storage and excluded from backups. */
class AiKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ai_settings", Context.MODE_PRIVATE)

    fun get(): String = prefs.getString("gemini_api_key", "").orEmpty()

    fun save(key: String) {
        prefs.edit().putString("gemini_api_key", key.trim()).apply()
    }
}
