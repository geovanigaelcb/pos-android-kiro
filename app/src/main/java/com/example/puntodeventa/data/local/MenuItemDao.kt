package com.example.puntodeventa.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MenuItemDao {

    // Not REPLACE: it deletes the old row first, and the cascade takes everything inside with it.
    @Upsert
    suspend fun insert(item: MenuItemEntity)

    @Query("SELECT * FROM menu_items")
    fun getAllMenuItems(): Flow<List<MenuItemEntity>>

    @Query("SELECT * FROM menu_items")
    suspend fun getAllMenuItemsOnce(): List<MenuItemEntity>

    @Query("DELETE FROM menu_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM menu_items")
    suspend fun deleteAll()
}
