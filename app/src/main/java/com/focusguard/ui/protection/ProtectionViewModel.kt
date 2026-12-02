package com.focusguard.ui.protection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusguard.data.AdultFilterProvider
import com.focusguard.data.ApprovalExecutor
import com.focusguard.data.ApprovalRepository
import com.focusguard.data.ChangeGuard
import com.focusguard.data.GuardResult
import com.focusguard.data.ProfileRepository
import com.focusguard.data.SettingsRepository
import com.focusguard.data.StrictRepository
import com.focusguard.data.TrustedClock
import com.focusguard.decision.Approvals
import com.focusguard.decision.CategoryTable
import com.focusguard.decision.EmbeddedBrowserPolicy
import com.focusguard.decision.IgnoredApps
import com.focusguard.decision.NewAppsPolicy
import com.focusguard.decision.RedirectAddress
import com.focusguard.decision.StrictMode
import com.focusguard.decision.UninstallGuard
import com.focusguard.decision.UnsupportedBrowserPolicy
import com.focusguard.decision.Weakening
import com.focusguard.model.ApprovalMode
import com.focusguard.model.StrictState
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ProtectionViewModel(
    private val settings: SettingsRepository,
    approvals: ApprovalRepository,
    private val strict: StrictRepository,
    private val guard: ChangeGuard,
    private val clock: TrustedClock,
    private val profiles: ProfileRepository,
    private val adultFilter: AdultFilterProvider,
    private val categories: CategoryTable,
) : ViewModel() {

    val adultBlockEnabled: StateFlow<Boolean> = settings.adultBlockEnabled
    val newApps: StateFlow<NewAppsPolicy> = settings.newApps
    val embeddedBrowsers: StateFlow<EmbeddedBrowserPolicy> = settings.embeddedBrowsers
    val detectedWebViewApps: StateFlow<Set<String>> = settings.detectedWebViewApps
    val foldFloating: StateFlow<Boolean> = settings.foldFloating
    val approvalMode: StateFlow<ApprovalMode> = approvals.mode
    val pendingApprovals = approvals.pending

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun strictState(nowMs: Long): StrictState {
        val now = Instant.ofEpochMilli(nowMs)
        return StrictMode.state(strict.config.value, clock.localAt(now), now)
    }

    /** Encender es libre; apagar pasa por el modo estricto y las aprobaciones. */
    fun setAdultBlock(enabled: Boolean) {
        if (!enabled && blocked(ApprovalExecutor.KEY_ADULT_OFF, Approvals.ACTION_ADULT_BLOCK)) return
        settings.setAdultBlockEnabled(enabled)
    }

    /** Encender o alargar el plazo es libre; apagarlo o acortarlo pasa por el modo estricto y las aprobaciones. */
    fun setNewApps(policy: NewAppsPolicy) {
        if (pendingBlocks(ApprovalExecutor.KEY_NEW_APPS)) return
        if (Weakening.newAppsWeakened(settings.newApps.value, policy) &&
            blocked(ApprovalExecutor.KEY_NEW_APPS, Weakening.ACTION_NEW_APPS, policy.encode())
        ) return
        settings.setNewApps(policy)
    }

    /** Encender o ampliar es libre; apagar, quitar apps o pasar de todas a algunas pasa por el modo estricto y las aprobaciones. */
    fun setEmbeddedBrowsers(policy: EmbeddedBrowserPolicy) {
        if (pendingBlocks(ApprovalExecutor.KEY_EMBEDDED)) return
        if (Weakening.embeddedBrowsersWeakened(settings.embeddedBrowsers.value, policy) &&
            blocked(ApprovalExecutor.KEY_EMBEDDED, Weakening.ACTION_EMBEDDED_BROWSERS, policy.encode())
        ) return
        settings.setEmbeddedBrowsers(policy)
    }

    val adminOffGrantUntilMs: StateFlow<Long> = settings.adminOffGrantUntilMs

    /**
     * Pide poder desactivar el administrador del dispositivo. Con el modo estricto activo no se puede; con aprobaciones se crea la solicitud
     * y, al aprobarse, se abre una ventana de 10 minutos; sin ellas se abre al momento (un toque consciente, no una puerta cerrada).
     */
    fun requestAdminOff() {
        val result = guard.requestUninstall(ApprovalExecutor.KEY_ADMIN_OFF, Approvals.ACTION_ADMIN_OFF)
        if (result is GuardResult.Blocked) {
            _message.value = result.message
            return
        }
        settings.grantAdminOff(UninstallGuard.grantUntil(clock.nowMs()))
        _message.value = "Ya puedes desactivarlo en los ajustes de Android durante 10 minutos."
    }

    fun setFoldFloating(enabled: Boolean) {
        if (!enabled && blocked(ApprovalExecutor.KEY_FOLD_FLOATING, Weakening.ACTION_FOLD_FLOATING)) return
        settings.setFoldFloating(enabled)
    }

    val safeSearch: StateFlow<Boolean> = settings.safeSearch

    /** Encender es libre; apagar pasa por el modo estricto y las aprobaciones. */
    fun setSafeSearch(enabled: Boolean) {
        if (!enabled && blocked(ApprovalExecutor.KEY_SAFE_SEARCH_OFF, Weakening.ACTION_SAFE_SEARCH)) return
        settings.setSafeSearch(enabled)
    }

    val unsupportedBrowsers: StateFlow<UnsupportedBrowserPolicy> = settings.unsupportedBrowsers

    /** Encender o quitar excepciones es libre; apagar o añadirlas pasa por el modo estricto y las aprobaciones. */
    fun setUnsupportedBrowsers(policy: UnsupportedBrowserPolicy) {
        if (pendingBlocks(ApprovalExecutor.KEY_UNSUPPORTED_BROWSERS)) return
        if (Weakening.unsupportedBrowsersWeakened(settings.unsupportedBrowsers.value, policy) &&
            blocked(ApprovalExecutor.KEY_UNSUPPORTED_BROWSERS, Weakening.ACTION_UNSUPPORTED_BROWSERS, policy.encode())
        ) return
        settings.setUnsupportedBrowsers(policy)
    }

    val ignoredApps: StateFlow<Set<String>> = settings.ignoredApps

    /** Quitar apps de la lista es libre; añadirlas pasa por el modo estricto y las aprobaciones, y no se puede con Ayúdame, Dormir o un candado. */
    fun setIgnoredApps(apps: Set<String>) {
        val current = settings.ignoredApps.value
        settings.removeIgnoredApps(current - apps)
        val added = apps - current
        if (added.isEmpty()) return
        viewModelScope.launch {
            if (!ignoringBlocked(ApprovalExecutor.KEY_IGNORED_APPS, IgnoredApps.encode(added))) settings.addIgnoredApps(added)
        }
    }

    val ignoredInPanic: StateFlow<Boolean> = settings.ignoredInPanic

    /** Apagar es libre; encender sigue las mismas reglas que añadir una app ignorada. */
    fun setIgnoredInPanic(enabled: Boolean) {
        if (!enabled) return settings.setIgnoredInPanic(false)
        viewModelScope.launch {
            if (!ignoringBlocked(ApprovalExecutor.KEY_IGNORED_IN_PANIC)) settings.setIgnoredInPanic(true)
        }
    }

    /** Aflojar lo ignorado no se puede con Ayúdame, Dormir o un candado, y pasa por el modo estricto y las aprobaciones. */
    private suspend fun ignoringBlocked(actionKey: String, payload: String? = null): Boolean {
        val reason = guard.ignoreAppsBlockedReason(profiles.profiles.first(), clock.now())
        if (reason != null) _message.value = reason
        return reason != null || blocked(actionKey, Weakening.ACTION_IGNORED_APPS, payload)
    }

    val redirectAddress: StateFlow<String> = settings.redirectAddress

    /** Guarda la dirección a la que se envía el navegador (B3), solo si es una web que no esté bloqueada ni sea para adultos. */
    fun setRedirectAddress(raw: String) {
        val address = RedirectAddress.parse(raw)
        if (address == null) {
            _message.value = "Escribe una dirección web, como wikipedia.org."
            return
        }
        viewModelScope.launch {
            val rejection = RedirectAddress.rejection(address, adultFilter.filter.value, profiles.profiles.first(), categories)
            if (rejection == null) settings.setRedirectAddress(address)
            _message.value = rejection ?: "Guardado."
        }
    }

    /** Una solicitud pendiente de esta política se aplicaría entera encima de lo que se guarde ahora: primero hay que resolverla. */
    private fun pendingBlocks(actionKey: String): Boolean {
        if (!guard.hasPending(actionKey)) return false
        _message.value = "Hay una solicitud de cambio pendiente de esto. Complétala o cancélala en Aprobaciones antes de cambiarlo."
        return true
    }

    /** true si el cambio no se hace ahora; deja el motivo en [message]. */
    private fun blocked(actionKey: String, actionId: Int, payload: String? = null): Boolean {
        val result = guard.check(actionKey, actionId, payload)
        if (result is GuardResult.Blocked) _message.value = result.message
        return result is GuardResult.Blocked
    }
}
