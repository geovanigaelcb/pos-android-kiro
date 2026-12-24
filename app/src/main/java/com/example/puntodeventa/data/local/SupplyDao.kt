package com.example.puntodeventa.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.example.puntodeventa.data.model.NOTHING_LEFT
import kotlinx.coroutines.flow.Flow

/** A supply as the inventory screen shows it; [uses] is how many products spend it. */
data class SupplyRow(
    val id: String,
    val name: String,
    val emoji: String,
    val unit: String,
    val stock: Double,
    val productId: String?,
    val uses: Int,
    val minStock: Double? = null,
    val cost: Double? = null
) {
    val isOut: Boolean get() = stock < NOTHING_LEFT

    /** Reached the warning, but there is still some. (spec 27, Req 1.2) */
    val isLow: Boolean get() = !isOut && minStock != null && stock <= minStock
}

/** One supply spent by one product. [own] marks the stock of the product itself. */
data class UseRow(
    val productId: String,
    val supplyId: String,
    val name: String,
    val unit: String,
    val stock: Double,
    val own: Boolean,
    val amount: Double,
    val minStock: Double? = null,
    val cost: Double? = null
)

data class ProductName(val id: String, val emoji: String, val name: String, val category: String = "")

data class ProductGives(val id: String, val amount: Double, val unit: String)

data class ProductRent(val id: String, val rentPer: String)

data class ProductCost(val id: String, val cost: Double)

/** How many more of a product can be sold; [low] when something it spends reached its warning. */
data class LeftRow(val productId: String, val units: Double, val low: Boolean = false)

@Dao
interface SupplyDao {

    // Not REPLACE: it would delete the row first and take the recipes that use it with it.
    @Upsert
    suspend fun save(supply: SupplyEntity)

    @Insert
    suspend fun insertUse(use: ProductSupplyEntity)

    @Query("DELETE FROM product_supplies WHERE productId = :productId")
    suspend fun deleteUses(productId: String)

    @Query("DELETE FROM product_supplies WHERE productId = :productId AND supplyId = :supplyId")
    suspend fun deleteUse(productId: String, supplyId: String)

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
               (SELECT COUNT(*) FROM (
                   SELECT u.productId FROM product_supplies u WHERE u.supplyId = s.id
                   UNION
                   SELECT g.productId FROM customization_options o INNER JOIN customization_groups g ON g.id = o.groupId
                   WHERE o.supplyId = s.id
               )) AS uses,
               s.minStock AS minStock, s.cost AS cost
        FROM supplies s LEFT JOIN products p ON p.id = s.productId
        ORDER BY COALESCE(p.name, s.name) COLLATE NOCASE ASC, s.id ASC
        """
    )
    fun allFlow(): Flow<List<SupplyRow>>

    @Query(
        """
        SELECT u.productId AS productId, s.id AS supplyId, s.name AS name, s.unit AS unit, s.stock AS stock,
               (s.productId IS NOT NULL) AS own, u.amount AS amount,
               s.minStock AS minStock, s.cost AS cost
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        ORDER BY s.name COLLATE NOCASE ASC, s.id ASC
        """
    )
    suspend fun allUses(): List<UseRow>

    @Query(
        """
        SELECT u.productId AS productId, s.id AS supplyId, s.name AS name, s.unit AS unit, s.stock AS stock,
               (s.productId IS NOT NULL) AS own, u.amount AS amount,
               s.minStock AS minStock, s.cost AS cost
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        ORDER BY s.name COLLATE NOCASE ASC, s.id ASC
        """
    )
    fun allUsesFlow(): Flow<List<UseRow>>

    @Query(
        """
        SELECT p.id AS id, p.emoji AS emoji, p.name AS name, c.name AS category
        FROM products p INNER JOIN categories c ON c.id = p.categoryId
        ORDER BY p.name COLLATE NOCASE ASC, p.id ASC
        """
    )
    fun productsFlow(): Flow<List<ProductName>>

    @Query("SELECT id, givesAmount AS amount, givesUnit AS unit FROM products WHERE givesAmount > 0 AND givesUnit IS NOT NULL")
    fun givesFlow(): Flow<List<ProductGives>>

    @Query("SELECT id, givesAmount AS amount, givesUnit AS unit FROM products WHERE givesAmount > 0 AND givesUnit IS NOT NULL")
    suspend fun givesOnce(): List<ProductGives>

    @Query("SELECT id FROM products WHERE sellsParts = 1")
    suspend fun soldByParts(): List<String>

    @Query("SELECT id, rentPer FROM products WHERE rentPer IS NOT NULL")
    suspend fun rented(): List<ProductRent>

    // ── Changes made by hand (spec 34, Req 2.2) ──────────────────────────────

    @Insert
    suspend fun insertMove(move: StockMoveEntity)

    @Query("SELECT * FROM stock_moves WHERE supplyId = :supplyId ORDER BY timestamp DESC, rowid DESC LIMIT 5")
    fun movesFlow(supplyId: String): Flow<List<StockMoveEntity>>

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
               (s.productId IS NOT NULL) AS own, u.amount AS amount,
               s.minStock AS minStock, s.cost AS cost
        FROM product_supplies u INNER JOIN supplies s ON s.id = u.supplyId
        WHERE u.productId = :productId
        ORDER BY s.name COLLATE NOCASE ASC, s.id ASC
        """
    )
    suspend fun usesOf(productId: String): List<UseRow>

    /** The supply that runs out first decides. (Req 2.2) */
    @Query(
        """
        SELECT u.productId AS productId, MIN(s.stock / u.amount) AS units,
               MAX(s.minStock IS NOT NULL AND s.stock <= s.minStock) AS low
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

    // ── Warnings, costs and extras (spec 27) ─────────────────────────────────

    @Query("UPDATE supplies SET minStock = :minStock, cost = :cost WHERE id = :id")
    suspend fun setLimits(id: String, minStock: Double?, cost: Double?)

    @Query("UPDATE customization_options SET supplyId = NULL, supplyAmount = 0 WHERE supplyId = :id")
    suspend fun forgetInOptions(id: String)

    @Query("SELECT * FROM customization_options WHERE id = :id")
    suspend fun option(id: String): CustomizationOptionEntity?

    @Query("SELECT * FROM customization_options WHERE supplyId IS NOT NULL")
    suspend fun optionsWithSupply(): List<CustomizationOptionEntity>

    @Query("SELECT id, cost FROM products WHERE cost IS NOT NULL")
    suspend fun productCosts(): List<ProductCost>

    @Query("SELECT cost FROM products WHERE id = :id")
    suspend fun productCost(id: String): Double?

    // ── What each sold line took (spec 25, Req 3.2) ──────────────────────────

    @Insert
    suspend fun insertTaken(rows: List<OrderItemSupplyEntity>)

    @Query("SELECT * FROM order_item_supplies WHERE orderItemId = :orderItemId")
    suspend fun takenBy(orderItemId: String): List<OrderItemSupplyEntity>

    @Query("DELETE FROM order_item_supplies WHERE orderItemId = :orderItemId")
    suspend fun forgetTaken(orderItemId: String)
}
