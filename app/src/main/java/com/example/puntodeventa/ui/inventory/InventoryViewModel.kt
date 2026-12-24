package com.example.puntodeventa.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.local.SupplyRow
import com.example.puntodeventa.data.model.InventoryDraft
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.repository.InventoryRepository
import com.example.puntodeventa.data.repository.NewUnit
import com.example.puntodeventa.data.repository.ProductStock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class InventoryViewModel(private val inventory: InventoryRepository) : ViewModel() {

    /** Null until it is read for the first time. */
    val rows: StateFlow<List<SupplyRow>?> =
        inventory.rows().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val products: StateFlow<List<ProductStock>?> =
        inventory.products().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val pantry: StateFlow<Pantry> =
        inventory.pantry().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Pantry())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun clearError() { _error.value = null }

    fun moves(id: String) = inventory.moves(id)

    /** (spec 34, Req 2.1) */
    internal fun adjust(id: String, how: Adjust, amount: Double, reason: String?) = run {
        when (how) {
            Adjust.ADD -> inventory.add(id, amount, reason)
            Adjust.TAKE -> inventory.add(id, -amount, reason)
            Adjust.SET -> inventory.setStock(id, amount, reason)
        }
    }
    fun create(name: String, unit: StockUnit, stock: Double, onCreated: (String) -> Unit) =
        run { onCreated(inventory.create(name, unit, stock)) }
    fun setUsers(supplyId: String, changes: Map<String, Double?>) = run { inventory.setUsers(supplyId, changes) }
    fun setLimits(id: String, minStock: Double?, cost: Double?) = run { inventory.setLimits(id, minStock, cost) }
    fun rename(id: String, name: String) = run { inventory.rename(id, name) }
    fun saveProduct(id: String, draft: InventoryDraft) = run { inventory.save(id, draft) }
    fun addUnit(unit: NewUnit) = run { inventory.saveUnit(unit) }
    fun deleteUnit(id: String) = run { inventory.deleteUnit(id) }
    fun delete(id: String) = run { inventory.delete(id) }

    private fun run(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "No se pudo guardar"
            }
        }
    }

    class Factory(private val inventory: InventoryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = InventoryViewModel(inventory) as T
    }
}
