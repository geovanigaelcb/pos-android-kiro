package com.example.puntodeventa.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** A new installation gets one empty menu with one category, and seeding never repeats. */
@RunWith(AndroidJUnit4::class)
class DatabaseSeederTest {

    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AppDatabase::class.java
    ).build()

    @After
    fun tearDown() = db.close()

    private fun count(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }

    @Test
    fun seedIfEmpty_createsOnlyTheInitialMenuAndCategory() = runBlocking {
        DatabaseSeeder().seedIfEmpty(db)
        DatabaseSeeder().seedIfEmpty(db)

        assertEquals(1, count("menu_items"))
        assertEquals(1, count("categories"))
        assertEquals(0, count("products"))
    }
}
