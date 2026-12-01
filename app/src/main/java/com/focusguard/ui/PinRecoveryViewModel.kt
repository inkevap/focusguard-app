package com.focusguard.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusguard.data.PartnerEventOutbox
import com.focusguard.data.ProfileLockRepository
import com.focusguard.data.StrictRepository
import com.focusguard.decision.PinRecovery
import com.focusguard.model.PartnerEventType
import com.focusguard.server.AccountStore
import com.focusguard.server.ApiResult
import com.focusguard.server.ServerApi
import kotlinx.coroutines.launch

/** H9: código al correo de la cuenta cuando se olvida el PIN o el patrón de entrada. No sirve para salir del modo estricto ni de un candado. */
class PinRecoveryViewModel(
    private val api: ServerApi,
    private val account: AccountStore,
    private val strict: StrictRepository,
    private val locks: ProfileLockRepository,
    private val partnerEvents: PartnerEventOutbox,
) : ViewModel() {

    var message by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** El servidor aceptó el código. Se olvida al salir de la pantalla o de la app. */
    var verified by mutableStateOf(false)
        private set

    /** Cuenta las veces que se ha salido, para descartar respuestas que lleguen tarde. */
    private var visit = 0

    /** Por qué no se puede pedir el código en este teléfono, o null si se puede. */
    val unavailableReason: String?
        get() = when {
            api.serverUrl == null -> "No hay servidor configurado, así que no se puede mandar el código."
            !account.hasSession -> "No hay ninguna cuenta con la sesión iniciada en este teléfono, así que no se puede mandar el código."
            else -> null
        }

    val canReset: Boolean
        get() = PinRecovery.canReset(strict.config.value.enabled, strict.request.value != null, locks.anyLocked())

    fun requestCode() = call({ api.requestPinCode() }) {
        // H11: el compañero se entera de que se olvidó (si los avisos están encendidos).
        // shortcut: un servidor anterior a este tipo lo rechaza y el aviso se pierde (la cola sigue); actualizar el servidor antes que la app.
        partnerEvents.record(PartnerEventType.PIN_RECOVERY)
        message = "Te hemos mandado un código al correo de tu cuenta. Vale 15 minutos."
    }

    fun verify(code: String) {
        val startedIn = visit
        call({ api.verifyPinCode(code) }) {
            // Si se salió mientras el servidor contestaba, el código ya no vale.
            if (startedIn == visit) {
                verified = true
                message = null
            }
        }
    }

    /** Guarda un PIN nuevo como entrada de la app. Devuelve si se pudo. */
    fun newPin(pin: String): Boolean {
        if (!mayReset()) return false
        if (!strict.setPin(pin)) {
            message = "El PIN debe tener de 4 a 8 dígitos."
            return false
        }
        strict.clearPattern()
        return true
    }

    /** Guarda un patrón nuevo como entrada de la app y olvida el PIN anterior, que tampoco se recuerda. Devuelve si se pudo. */
    fun newPattern(dots: List<Int>): Boolean {
        if (!mayReset()) return false
        if (!strict.setPattern(dots)) {
            message = "El patrón debe unir al menos 4 puntos."
            return false
        }
        strict.clearPin()
        return true
    }

    fun leave() {
        visit++
        verified = false
        message = null
    }

    /** Se vuelve a mirar al guardar: algo pudo activarse desde que se comprobó el código. */
    private fun mayReset() = verified && canReset

    private fun call(request: suspend () -> ApiResult<Unit>, onOk: () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            when (val result = request()) {
                is ApiResult.Ok -> onOk()
                is ApiResult.Failure -> message = result.error.message
            }
            busy = false
        }
    }
}
