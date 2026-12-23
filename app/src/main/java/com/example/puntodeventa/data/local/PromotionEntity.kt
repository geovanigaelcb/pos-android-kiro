package com.example.puntodeventa.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A row of data.model.Promotion. (spec 26) */
@Entity(tableName = "promotions")
data class PromotionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val value: Double,
    val buy: Int,
    val pay: Int,
    val scope: String,
    val targetId: String?,
    /** Days of the week as digits, 1 = Monday; empty is every day. */
    val days: String,
    val active: Boolean
)

@Dao
interface PromotionDao {
    @Query("SELECT * FROM promotions ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun allFlow(): Flow<List<PromotionEntity>>

    @Upsert
    suspend fun save(promotion: PromotionEntity)

    @Query("DELETE FROM promotions WHERE id = :id")
    suspend fun delete(id: String)
}
