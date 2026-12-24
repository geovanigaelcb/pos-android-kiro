package com.example.puntodeventa.ui.rentals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.local.Rental
import com.example.puntodeventa.data.repository.OrderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RentalsViewModel(private val orders: OrderRepository) : ViewModel() {

    /** Null until it is read for the first time. */
    val out: StateFlow<List<Rental>?> =
        orders.rentedFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val returned: StateFlow<List<Rental>> =
        orders.returnedFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun giveBack(rental: Rental) {
        viewModelScope.launch {
            _message.value = try {
                orders.returnRental(rental.itemId)
                "${rental.productName}: regresado"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: "No se pudo guardar"
            }
        }
    }

    class Factory(private val orders: OrderRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = RentalsViewModel(orders) as T
    }
}
