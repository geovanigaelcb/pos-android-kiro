package com.example.puntodeventa.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A supply as the inventory screen shows it; [uses] is how many products spend it. */
data class SupplyRow(
    val id: String,
    val name: String,
    val emoji: String,
    val unit: String,
    val stock: Double,
    val productId: String?,
    val uses: Int
)

/** One supply spent by one product. [own] marks the stock of the product itself. */
data class UseRow(
    val productId: String,
    val supplyId: String,
    val name: String,
    val unit: String,
    val stock: Double,
    val own: Boolean,
    val amount: Double
)

data class ProductName(val id: String, val emoji: String, val name: String)

/** How many more of a product can be sold. */
data class LeftRow(val productId: String, val units: Double)

@Dao
interface SupplyDao {

    // Not REPLACE: it would delete the row first and take the recipes that use it with it.
    @Upsert
    suspend fun save(supply: SupplyEntity)

    @Insert
    suspend fun insertUse(use: ProductSupplyEntity)

    @Query("DELETE FROM product_supplies WHERE productId = :productId")
    suspend fun deleteUses(productId: String)

    @Query("DELETE FROM supplies WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM supplies WHERE id = :id")
    suspend fun find(id: String): SupplyEntity?

    @Query("SELECT * FROM supplies WHERE productId = :productId")
    suspend fun ownSupply(productId: String): SupplyEntity?

    @Query("SELECT * FROM supplies WHERE productId IS NULL ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun sharedOnce(): List<SupplyEntity>

    @Query("SELECT * FROM supplies WHERE productId IS NULL ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun sharedFlow(): Flow<List<SupplyEntity>>

    @Query(
        """
        SELECT s.id AS id, COALESCE(p.name, s.name) AS name, COALESCE(p.emoji, '') AS emoji, s.unit AS unit,
               s.stock AS stock, s.productId AS productId,
               (SELECT COUNT(*) FROM product_supplies u WHERE u.supplyId = s.id) AS uses
        FROM supplies s LEFT JOIN products p ON p.id = s.productId
        ORDER BY COALESCE(p.name, s.name) COLLATE NOCASE ASC, s.id ASC
        """
    )
    fun allFlow(): Flow<List<SupplyRow>>

    @Query(
        """
        SELECT u.productId AS productId, s.id AS supplyId, s.name AS name, s.unit AS unit, s.stock AS stock,
               (s.productId IS NOT NULL) AS own, u.amount AS amount
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        ORDER BY s.name COLLATE NOCASE ASC, s.id ASC
        """
    )
    suspend fun allUses(): List<UseRow>

    @Query(
        """
        SELECT u.productId AS productId, s.id AS supplyId, s.name AS name, s.unit AS unit, s.stock AS stock,
               (s.productId IS NOT NULL) AS own, u.amount AS amount
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        ORDER BY s.name COLLATE NOCASE ASC, s.id ASC
        """
    )
    fun allUsesFlow(): Flow<List<UseRow>>

    @Query("SELECT id, emoji, name FROM products ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun productsFlow(): Flow<List<ProductName>>

    // ── Units of the user (spec 22) ──────────────────────────────────────────

    @Upsert
    suspend fun saveUnit(unit: StockUnitEntity)

    @Query("DELETE FROM stock_units WHERE id = :id")
    suspend fun deleteUnit(id: String)

    @Query("SELECT * FROM stock_units ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun unitsFlow(): Flow<List<StockUnitEntity>>

    @Query("SELECT * FROM stock_units ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun unitsOnce(): List<StockUnitEntity>

    @Query("SELECT COUNT(*) FROM supplies WHERE unit = :id")
    suspend fun countWithUnit(id: String): Int

    @Query(
        """
        SELECT u.productId AS productId, s.id AS supplyId, s.name AS name, s.unit AS unit, s.stock AS stock,
               (s.productId IS NOT NULL) AS own, u.amount AS amount
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        WHERE u.productId = :productId
        ORDER BY s.name COLLATE NOCASE ASC, s.id ASC
        """
    )
    suspend fun usesOf(productId: String): List<UseRow>

    /** The supply that runs out first decides. (Req 2.2) */
    @Query(
        """
        SELECT u.productId AS productId, MIN(s.stock / u.amount) AS units
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        WHERE u.amount > 0
        GROUP BY u.productId
        """
    )
    fun leftFlow(): Flow<List<LeftRow>>

    @Query("UPDATE supplies SET stock = ROUND(stock + :amount, 9) WHERE id = :id")
    suspend fun add(id: String, amount: Double)

    @Query("UPDATE supplies SET stock = ROUND(:stock, 9) WHERE id = :id")
    suspend fun setStock(id: String, stock: Double)

    /** Takes out what selling [quantity] of a product spends; does nothing if it has no inventory. (Req 2.1) */
    @Query(
        """
        UPDATE supplies SET stock = ROUND(stock - :quantity *
            (SELECT u.amount FROM product_supplies u WHERE u.productId = :productId AND u.supplyId = supplies.id), 9)
        WHERE id IN (SELECT supplyId FROM product_supplies WHERE productId = :productId)
        """
    )
    suspend fun spend(productId: String, quantity: Int)
}
