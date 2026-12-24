package com.example.puntodeventa.data.repository

import androidx.room.withTransaction
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.CustomizationOptionEntity
import com.example.puntodeventa.data.local.LeftRow
import com.example.puntodeventa.data.local.ProductGives
import com.example.puntodeventa.data.local.ProductSupplyEntity
import com.example.puntodeventa.data.local.StockMoveEntity
import com.example.puntodeventa.data.local.StockUnitEntity
import com.example.puntodeventa.data.local.SupplyEntity
import com.example.puntodeventa.data.local.SupplyRow
import com.example.puntodeventa.data.local.UseRow
import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.data.model.InventoryDraft
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.SupplyOption
import com.example.puntodeventa.data.model.SupplyUse
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.model.readableAmount
import java.util.UUID
import kotlin.math.floor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** A product in the inventory screen; [left] is how many more can be sold. */
data class ProductStock(
    val id: String,
    val emoji: String,
    val name: String,
    val inventory: InventoryDraft,
    val left: Int?,
    /** Its own stock, when it is counted as it is. */
    val supplyId: String?,
    val low: Boolean = false,
    val category: String = ""
)

/** A unit about to be added: one of it is [amount] of [base], or a thing of its own. */
data class NewUnit(val name: String, val base: StockUnit?, val amount: Double, val id: String = UUID.randomUUID().toString()) {
    val unit: StockUnit get() = StockUnit.custom(id, name, base, amount)
}

/** What there is, what each product spends, purchases and counts. (spec 21) */
class InventoryRepository(private val database: AppDatabase) {

    private val dao get() = database.supplyDao()

    fun rows(): Flow<List<SupplyRow>> = dao.allFlow()

    fun units(): Flow<List<StockUnit>> = dao.unitsFlow().map(::unitsOf)

    private suspend fun unitsOnce(): List<StockUnit> = unitsOf(dao.unitsOnce())

    /** The supplies a recipe can use and every unit there is. */
    fun pantry(): Flow<Pantry> = combine(dao.sharedFlow(), units()) { list, units ->
        Pantry(list.map { it.toOption(units) }, units)
    }

    suspend fun pantryOnce(): Pantry {
        val units = unitsOnce()
        return Pantry(dao.sharedOnce().map { it.toOption(units) }, units)
    }

    /** Every product with its inventory, or without one. */
    fun products(): Flow<List<ProductStock>> =
        combine(dao.productsFlow(), dao.allUsesFlow(), units(), dao.leftFlow()) { products, uses, units, rows ->
            val left = leftOf(rows)
            val low = rows.filter { it.low }.map { it.productId }.toSet()
            val byProduct = uses.groupBy { it.productId }
            products.map { product ->
                val own = byProduct[product.id].orEmpty()
                ProductStock(
                    product.id, product.emoji, product.name, draftOf(own, units), left[product.id]?.toInt(),
                    own.firstOrNull { it.own }?.supplyId, product.id in low, product.category
                )
            }
        }

    /** What one of each product is, for those where it is known. (spec 31, Req 1) */
    fun gives(): Flow<Map<String, Gives>> = combine(dao.givesFlow(), dao.allUsesFlow(), units(), ::givesOf)

    /** How many are left of every product that has an inventory. */
    fun left(): Flow<Map<String, Double>> = dao.leftFlow().map(::leftOf)

    // The tiny margin keeps 0.3 / 0.1 from counting as 2.
    private fun leftOf(rows: List<LeftRow>) = rows.associate { it.productId to floor((it.units + 1e-6) * 1000) / 1000 }

    /** How many things are out or almost. (spec 27, Req 1.2) */
    fun toBuy(): Flow<Int> = dao.allFlow().map { rows -> rows.count { it.isOut || it.isLow } }

    /** Products that spend something that is almost gone. (spec 27, Req 1.2) */
    fun low(): Flow<Set<String>> = dao.leftFlow().map { rows -> rows.filter { it.low }.map { it.productId }.toSet() }

    suspend fun setLimits(id: String, minStock: Double?, cost: Double?) = dao.setLimits(id, minStock, cost)

    suspend fun load(productId: String): InventoryDraft = draftOf(dao.usesOf(productId), unitsOnce())

    /** Writes the inventory of a product that is already saved. */
    suspend fun save(productId: String, draft: InventoryDraft) = database.withTransaction {
        draft.error?.let { throw IllegalStateException(it) }
        val own = dao.ownSupply(productId)
        dao.deleteUses(productId)
        if (own != null && draft.mode != StockMode.PRODUCT) dao.delete(own.id)
        when (draft.mode) {
            StockMode.NONE -> Unit
            StockMode.PRODUCT -> {
                val id = own?.id ?: newId()
                // A count nobody touched stays as it is now: there may have been sales meanwhile. (Req 5.2)
                val stock = if (own != null && !draft.stockEdited) own.stock else parseQuantity(draft.stockText)!!
                // The warning and the cost were given in the old unit. (spec 27, Req 1.1)
                val kept = own?.takeIf { it.unit == draft.unit.id }
                dao.save(SupplyEntity(id, "", draft.unit.id, stock, productId, kept?.minStock, kept?.cost))
                dao.insertUse(ProductSupplyEntity(productId, id, parseQuantity(draft.perSaleText)!!))
            }
            StockMode.RECIPE -> {
                val shared = dao.sharedOnce()
                val units = unitsOnce()
                for (use in draft.uses) {
                    val existing = shared.firstOrNull { it.id == use.supplyId }
                        ?: shared.firstOrNull { sameName(it.name, use.name) }
                    val supply = existing
                        ?: SupplyEntity(newId(), use.name.trim(), use.unit.id, 0.0).also { dao.save(it) }
                    val counted = StockUnit.of(supply.unit, units)
                    val amount = use.unit.convert(use.amount!!, counted)
                        ?: error("${supply.name} ya se cuenta en ${counted.label.lowercase()}")
                    dao.insertUse(ProductSupplyEntity(productId, supply.id, amount))
                }
            }
        }
    }

    /** Same recipe, or its own count starting at zero. */
    suspend fun copy(fromProductId: String, toProductId: String) {
        val draft = load(fromProductId)
        if (draft.mode != StockMode.NONE) save(toProductId, draft.copy(stockText = "0"))
    }

    // ── Inventory screen (Req 3) ─────────────────────────────────────────────

    /** Puts in, or takes out when it is less than 0, and writes down why. (spec 34, Req 2) */
    suspend fun add(id: String, amount: Double, reason: String? = null) = database.withTransaction {
        dao.add(id, amount)
        dao.insertMove(StockMoveEntity(newId(), id, amount, reason, System.currentTimeMillis()))
    }

    suspend fun setStock(id: String, stock: Double, reason: String? = null) = database.withTransaction {
        val before = dao.find(id)?.stock ?: error("Ya no existe")
        dao.setStock(id, stock)
        dao.insertMove(StockMoveEntity(newId(), id, stock - before, reason, System.currentTimeMillis()))
    }

    fun moves(id: String): Flow<List<StockMoveEntity>> = dao.movesFlow(id)

    /** The id of the new ingredient. */
    suspend fun create(name: String, unit: StockUnit, stock: Double): String = database.withTransaction {
        requireFreeName(name, null)
        newId().also { dao.save(SupplyEntity(it, name.trim(), unit.id, stock)) }
    }

    /** What some products spend of one ingredient, null to stop; the rest of each recipe stays. (spec 32, Req 1.4) */
    suspend fun setUsers(supplyId: String, changes: Map<String, Double?>) = database.withTransaction {
        check(dao.find(supplyId) != null) { "Ese ingrediente ya no existe" }
        for ((productId, amount) in changes) {
            check(dao.ownSupply(productId) == null) { "Uno de los productos ya se cuenta por su cuenta" }
            dao.deleteUse(productId, supplyId)
            if (amount != null) dao.insertUse(ProductSupplyEntity(productId, supplyId, amount))
        }
    }

    suspend fun rename(id: String, name: String) = database.withTransaction {
        requireFreeName(name, id)
        dao.find(id)?.let { dao.save(it.copy(name = name.trim())) }
    }

    suspend fun delete(id: String) = database.withTransaction {
        dao.forgetInOptions(id)
        dao.delete(id)
    }

    private suspend fun requireFreeName(name: String, exceptId: String?) {
        check(name.isNotBlank()) { "Escribe el nombre" }
        check(dao.sharedOnce().none { it.id != exceptId && sameName(it.name, name) }) { "Ya tienes un ingrediente con ese nombre" }
    }

    // ── Units of the user (spec 22) ──────────────────────────────────────────

    suspend fun saveUnit(unit: NewUnit) = dao.saveUnit(StockUnitEntity(unit.id, unit.name.trim(), unit.base?.id, unit.amount))

    suspend fun deleteUnit(id: String) = database.withTransaction {
        check(dao.countWithUnit(id) == 0) { "No se puede borrar: hay cosas contadas con esa medida" }
        dao.deleteUnit(id)
    }

    suspend fun unitRows(): List<StockUnitEntity> = dao.unitsOnce()

    suspend fun restoreUnits(units: List<StockUnitEntity>) {
        // One that is already here keeps its meaning: things are counted with it.
        val known = dao.unitsOnce().map { it.id }.toSet()
        units.filter { it.id !in known }.forEach { dao.saveUnit(it) }
    }

    // ── Catalog copies (Req 5.3) ─────────────────────────────────────────────

    /** What every product spends, to put it back after the catalog is replaced. */
    suspend fun snapshot(): Map<String, List<UseRow>> = dao.allUses().groupBy { it.productId }

    /** Puts [uses] in a product; a supply that no longer exists is created again. */
    suspend fun restore(productId: String, uses: List<UseRow>) {
        for (use in uses) {
            val supplyId = if (use.own) {
                newId().also { dao.save(SupplyEntity(it, "", use.unit, use.stock, productId, use.minStock, use.cost)) }
            } else {
                dao.sharedOnce().firstOrNull { sameName(it.name, use.name) }?.id
                    ?: newId().also { dao.save(SupplyEntity(it, use.name, use.unit, use.stock, null, use.minStock, use.cost)) }
            }
            dao.insertUse(ProductSupplyEntity(productId, supplyId, use.amount))
        }
    }

    /** Options that spend something, by their id. (spec 27, Req 2.2) */
    suspend fun optionUses(): Map<String, CustomizationOptionEntity> = dao.optionsWithSupply().associateBy { it.id }

    suspend fun productsSoldByParts(): Set<String> = dao.soldByParts().toSet()

    suspend fun productsRented(): Map<String, String> = dao.rented().associate { it.id to it.rentPer }

    suspend fun productGives(): Map<String, ProductGives> = dao.givesOnce().associateBy { it.id }

    suspend fun productCosts(): Map<String, Double> = dao.productCosts().associate { it.id to it.cost }

    suspend fun nameOf(supplyId: String): Pair<String, String>? = dao.find(supplyId)?.let { it.name to it.unit }

    /** The ingredient with that name, created empty when there is none. */
    suspend fun supplyNamed(name: String, unit: String): String =
        dao.sharedOnce().firstOrNull { sameName(it.name, name) }?.id
            ?: newId().also { dao.save(SupplyEntity(it, name.trim(), unit, 0.0)) }

    private fun SupplyEntity.toOption(units: List<StockUnit>) = SupplyOption(id, name, StockUnit.of(unit, units))

    private fun sameName(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

    private fun newId() = UUID.randomUUID().toString()

    companion object {
        internal fun unitsOf(own: List<StockUnitEntity>): List<StockUnit> = StockUnit.with(own.map { row ->
            StockUnit.custom(row.id, row.name, row.baseUnit?.let { StockUnit.of(it) }, row.amount)
        })

        /** What was told, or what each sale takes from the product's own count. (spec 31, Req 1.2) */
        internal fun givesOf(told: List<ProductGives>, uses: List<UseRow>, units: List<StockUnit>): Map<String, Gives> =
            uses.filter { it.own && it.amount > 0 }.associate { it.productId to Gives(it.amount, StockUnit.of(it.unit, units)) } +
                told.associate { it.id to Gives(it.amount, StockUnit.of(it.unit, units)) }

        internal fun draftOf(uses: List<UseRow>, units: List<StockUnit> = StockUnit.entries): InventoryDraft {
            val own = uses.firstOrNull { it.own }
            return when {
                own != null -> InventoryDraft(
                    mode = StockMode.PRODUCT,
                    unit = StockUnit.of(own.unit, units),
                    stockText = quantityText(own.stock),
                    perSaleText = quantityText(own.amount),
                    loadedStockText = quantityText(own.stock)
                )
                uses.isEmpty() -> InventoryDraft()
                else -> InventoryDraft(
                    mode = StockMode.RECIPE,
                    uses = uses.map {
                        val unit = StockUnit.of(it.unit, units)
                        val (amount, amountUnit) = readableAmount(it.amount, unit)
                        SupplyUse(it.name, unit, quantityText(amount), amountUnit, it.supplyId)
                    }
                )
            }
        }
    }
}
