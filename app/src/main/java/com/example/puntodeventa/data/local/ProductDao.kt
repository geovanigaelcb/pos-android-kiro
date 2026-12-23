package com.example.puntodeventa.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {

    // Not REPLACE: it deletes the old row first, and the cascade takes everything inside with it.
    @Upsert
    suspend fun insert(product: ProductEntity)

    @Query("SELECT * FROM products WHERE categoryId = :categoryId ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun getProductsByCategory(categoryId: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE categoryId = :categoryId")
    suspend fun getProductsByCategoryOnce(categoryId: String): List<ProductEntity>

    @Query("SELECT * FROM products WHERE categoryId = :categoryId AND isActive = 1")
    fun getActiveProductsByCategory(categoryId: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isActive = 1 ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun getAllActive(): Flow<List<ProductEntity>>

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM products")
    suspend fun deleteAll()
}
