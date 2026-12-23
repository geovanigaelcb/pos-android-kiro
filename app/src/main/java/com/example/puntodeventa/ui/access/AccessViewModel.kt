package com.example.puntodeventa.ui.access

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.puntodeventa.data.repository.AccessRepository
import com.example.puntodeventa.data.repository.Area
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AccessState(
    val locked: Set<Area> = emptySet(),
    /** The password was typed, and nobody has gone back to selling since. */
    val unlocked: Boolean = false,
    /** What the password is being asked for, or null when it is not. */
    val askingFor: String? = null,
    val error: String? = null,
    val usesDefault: Boolean = false
) {
    fun allows(area: Area) = unlocked || area !in locked
}

/** Decides what opens and what asks for the password first. (spec 23) */
class AccessViewModel(
    private val access: AccessRepository,
    private val now: () -> Long = SystemClock::elapsedRealtime
) : ViewModel() {

    private val _state = MutableStateFlow(AccessState(locked = access.locked, usesDefault = access.usesDefault))
    val state: StateFlow<AccessState> = _state.asStateFlow()

    private var pending: (() -> Unit)? = null
    private var once = false
    private var failures = 0
    private var waitUntil = 0L
    private var leftAt: Long? = null

    fun request(area: Area, action: () -> Unit) =
        if (_state.value.allows(area)) action() else ask(area.label, action)

    /** For one action in the middle of selling: the password does it and opens nothing else. (spec 25, Req 3.3) */
    fun requestOnce(area: Area, action: () -> Unit) =
        if (_state.value.allows(area)) action() else ask(area.label, action, onlyOnce = true)

    /** The permissions themselves always need the password, whatever is locked. (Req 1.4) */
    fun requestAdmin(action: () -> Unit) =
        if (_state.value.unlocked) action() else ask("Contraseña y permisos", action)

    private fun ask(label: String, action: () -> Unit, onlyOnce: Boolean = false) {
        pending = action
        once = onlyOnce
        _state.update { it.copy(askingFor = label, error = null) }
    }

    fun cancel() {
        pending = null
        _state.update { it.copy(askingFor = null, error = null) }
    }

    fun submit(password: String) {
        val left = waitUntil - now()
        if (left > 0) {
            _state.update { it.copy(error = "Espera ${(left + 999) / 1000} segundos y vuelve a intentar") }
            return
        }
        if (!access.check(password)) {
            failures++
            val wait = failures >= MAX_FAILURES
            if (wait) {
                failures = 0
                waitUntil = now() + WAIT_MILLIS
            }
            _state.update {
                it.copy(error = if (wait) "Muchos intentos. Espera 30 segundos" else "Esa no es la contraseña")
            }
            return
        }
        failures = 0
        val action = pending
        pending = null
        _state.update { it.copy(unlocked = it.unlocked || !once, askingFor = null, error = null) }
        action?.invoke()
    }

    fun lock() = _state.update { it.copy(unlocked = false) }

    fun setLocked(area: Area, locked: Boolean) {
        access.locked = if (locked) _state.value.locked + area else _state.value.locked - area
        _state.update { it.copy(locked = access.locked) }
    }

    /** @return what is wrong, or null when it was changed. */
    fun changePassword(password: String, again: String): String? {
        passwordError(password, again)?.let { return it }
        access.change(password)
        _state.update { it.copy(usesDefault = access.usesDefault) }
        return null
    }

    fun onAppHidden() { leftAt = now() }

    /** Coming right back, from choosing a file for example, does not ask again. (Req 1.5) */
    fun onAppShown() {
        if (leftAt?.let { now() - it >= AWAY_MILLIS } == true) lock()
        leftAt = null
    }

    class Factory(private val access: AccessRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AccessViewModel(access) as T
    }

    companion object {
        const val MAX_FAILURES = 5
        const val WAIT_MILLIS = 30_000L
        const val AWAY_MILLIS = 120_000L

        fun passwordError(password: String, again: String): String? = when {
            password.length < AccessRepository.MIN_LENGTH -> "Usa al menos ${AccessRepository.MIN_LENGTH} números o letras"
            password != password.trim() -> "No puede empezar ni terminar con un espacio"
            password != again -> "Las dos no son iguales"
            else -> null
        }
    }
}
