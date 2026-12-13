package com.example.puntodeventa.data.repository

import android.content.SharedPreferences

/**
 * How big the whole app is drawn, as a percentage of its normal size. It is read before the first
 * screen exists, so it lives in SharedPreferences instead of DataStore.
 */
class UiScaleRepository(private val prefs: SharedPreferences) {

    var percent: Int
        get() = clamp(runCatching { prefs.getInt(KEY, NORMAL) }.getOrDefault(NORMAL))
        // Committed at once: the screen is rebuilt right after and reads it again.
        set(value) {
            prefs.edit().putInt(KEY, clamp(value)).commit()
        }

    companion object {
        const val PREFS_NAME = "ui_scale"
        const val NORMAL = 100
        const val MIN = 70
        const val MAX = 130
        const val STEP = 10
        private const val KEY = "percent"

        fun clamp(percent: Int): Int = percent.coerceIn(MIN, MAX)
    }
}
