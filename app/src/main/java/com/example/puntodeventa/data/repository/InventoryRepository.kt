package com.example.puntodeventa.data.repository

import androidx.room.withTransaction
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.ProductSupplyEntity
import com.example.puntodeventa.data.local.SupplyEntity
import com.example.puntodeventa.data.local.SupplyRow
import com.example.puntodeventa.data.local.UseRow
import com.example.puntodeventa.data.model.InventoryDraft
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
import kotlinx.coroutines.flow.map

/** What there is, what each product spends, purchases and counts. (spec 21) */
class InventoryRepository(private val database: AppDatabase) {

    private val dao get() = database.supplyDao()

    fun rows(): Flow<List<SupplyRow>> = dao.allFlow()

    /** The supplies a recipe can use. */
    fun options(): Flow<List<SupplyOption>> = dao.sharedFlow().map { list -> list.map { it.toOption() } }

    suspend fun optionsOnce(): List<SupplyOption> = dao.sharedOnce().map { it.toOption() }

    /** Whole units left of every product that has an inventory. */
    fun left(): Flow<Map<String, Int>> = dao.leftFlow().map { rows ->
        // The tiny margin keeps 0.3 / 0.1 from counting as 2.
        rows.associate { it.productId to floor(it.units + 1e-6).toInt() }
    }

    suspend fun load(productId: String): InventoryDraft = draftOf(dao.usesOf(productId))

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
                dao.save(SupplyEntity(id, "", draft.unit.name, stock, productId))
                dao.insertUse(ProductSupplyEntity(productId, id, parseQuantity(draft.perSaleText)!!))
            }
            StockMode.RECIPE -> {
                val shared = dao.sharedOnce()
                for (use in draft.uses) {
                    val existing = shared.firstOrNull { it.id == use.supplyId }
                        ?: shared.firstOrNull { sameName(it.name, use.name) }
                    val supply = existing
                        ?: SupplyEntity(newId(), use.name.trim(), use.unit.name, 0.0).also { dao.save(it) }
                    val amount = use.unit.convert(use.amount!!, StockUnit.of(supply.unit))
                        ?: error("${supply.name} ya se cuenta en ${StockUnit.of(supply.unit).label.lowercase()}")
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

    suspend fun add(id: String, amount: Double) = dao.add(id, amount)

    suspend fun setStock(id: String, stock: Double) = dao.setStock(id, stock)

    suspend fun create(name: String, unit: StockUnit, stock: Double) = database.withTransaction {
        requireFreeName(name, null)
        dao.save(SupplyEntity(newId(), name.trim(), unit.name, stock))
    }

    suspend fun rename(id: String, name: String) = database.withTransaction {
        requireFreeName(name, id)
        dao.find(id)?.let { dao.save(it.copy(name = name.trim())) }
    }

    suspend fun delete(id: String) = dao.delete(id)

    private suspend fun requireFreeName(name: String, exceptId: String?) {
        check(name.isNotBlank()) { "Escribe el nombre" }
        check(dao.sharedOnce().none { it.id != exceptId && sameName(it.name, name) }) { "Ya tienes un insumo con ese nombre" }
    }

    // ── Catalog copies (Req 5.3) ─────────────────────────────────────────────

    /** What every product spends, to put it back after the catalog is replaced. */
    suspend fun snapshot(): Map<String, List<UseRow>> = dao.allUses().groupBy { it.productId }

    /** Puts [uses] in a product; a supply that no longer exists is created again. */
    suspend fun restore(productId: String, uses: List<UseRow>) {
        for (use in uses) {
            val supplyId = if (use.own) {
                newId().also { dao.save(SupplyEntity(it, "", use.unit, use.stock, productId)) }
            } else {
                dao.sharedOnce().firstOrNull { sameName(it.name, use.name) }?.id
                    ?: newId().also { dao.save(SupplyEntity(it, use.name, use.unit, use.stock)) }
            }
            dao.insertUse(ProductSupplyEntity(productId, supplyId, use.amount))
        }
    }

    private fun SupplyEntity.toOption() = SupplyOption(id, name, StockUnit.of(unit))

    private fun sameName(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

    private fun newId() = UUID.randomUUID().toString()

    companion object {
        internal fun draftOf(uses: List<UseRow>): InventoryDraft {
            val own = uses.firstOrNull { it.own }
            return when {
                own != null -> InventoryDraft(
                    mode = StockMode.PRODUCT,
                    unit = StockUnit.of(own.unit),
                    stockText = quantityText(own.stock),
                    perSaleText = quantityText(own.amount),
                    loadedStockText = quantityText(own.stock)
                )
                uses.isEmpty() -> InventoryDraft()
                else -> InventoryDraft(
                    mode = StockMode.RECIPE,
                    uses = uses.map {
                        val unit = StockUnit.of(it.unit)
                        val (amount, amountUnit) = readableAmount(it.amount, unit)
                        SupplyUse(it.name, unit, quantityText(amount), amountUnit, it.supplyId)
                    }
                )
            }
        }
    }
}
