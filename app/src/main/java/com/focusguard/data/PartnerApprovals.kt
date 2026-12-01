package com.focusguard.data

import com.focusguard.decision.Approvals
import com.focusguard.model.ApprovalMode
import com.focusguard.model.ApprovalRequest
import com.focusguard.model.RemoteStatus
import com.focusguard.server.AccountStore
import com.focusguard.server.ApiError
import com.focusguard.server.ApiResult
import com.focusguard.server.map
import com.focusguard.server.ServerApi
import java.time.Instant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que `PartnerApprovals` necesita de las solicitudes locales. */
interface PartnerRequestStore {
    val pending: StateFlow<List<ApprovalRequest>>

    fun setRemote(id: Long, remoteId: String?, status: RemoteStatus)

    fun remove(id: Long)

    /** Solicitudes sustituidas o canceladas que siguen vivas en el servidor: hay que retirarlas. */
    val replaced: List<ApprovalRequest> get() = emptyList()

    fun addReplaced(request: ApprovalRequest) = Unit

    fun forgetReplaced(request: ApprovalRequest) = Unit
}

/** Estados en los que el compañero ya respondió. */
private val RESOLVED = setOf(RemoteStatus.APPROVED, RemoteStatus.REJECTED)

/**
 * Lleva las solicitudes que se aprueban por el compañero entre el teléfono y el servidor: las envía, consulta su estado y,
 * al aplicarlas, las marca como usadas (una aprobación vale una sola vez).
 */
class PartnerApprovals(
    private val api: ServerApi,
    private val store: PartnerRequestStore,
    private val account: AccountStore,
    private val now: () -> Instant = Instant::now,
) {
    private val lock = Mutex()

    /** Solicitudes que el servidor rechazó al enviarlas (no por falta de red): no se reintentan solas cada pocos segundos. */
    private val refused = mutableMapOf<Long, ApiResult.Failure>()

    /** Envía las que faltan y actualiza las que esperan. Devuelve el primer error que no sea de conexión, para mostrarlo. */
    suspend fun sync(): ApiResult<Unit> = lock.withLock {
        var failure: ApiResult.Failure? = null
        // Antes de mandar nada se retiran las sustituidas, para que sus enlaces dejen de valer.
        retireReplaced()
        for (request in store.pending.value.filter { it.mode == ApprovalMode.PARTNER }) {
            val result = when {
                // Una solicitud con espera previa no sale hasta que pase (así el compañero no recibe el correo antes de tiempo).
                request.remoteId == null -> refused[request.id] ?: if (isWaitingItsTime(request)) ApiResult.Ok(Unit) else send(request)
                request.remote == RemoteStatus.WAITING -> refresh(request)
                else -> ApiResult.Ok(Unit)
            }
            if (result is ApiResult.Failure && failure == null && result.error != ApiError.Offline) failure = result
        }
        // Y las que se sustituyeron mientras salían.
        retireReplaced()
        failure ?: ApiResult.Ok(Unit)
    }

    /** Retira del servidor las sustituidas. Sin conexión, con el servidor caído o la sesión caducada se guardan para otra vez. */
    private suspend fun retireReplaced() {
        for (old in store.replaced) {
            val result = cancel(old)
            val later = result is ApiResult.Failure && (result.error.retryable || result.error == ApiError.SessionExpired)
            // Cualquier otro rechazo (ya respondida, caducada, de otra cuenta) no cambia por insistir.
            if (!later) store.forgetReplaced(old)
        }
    }

    /**
     * ¿Queda algo por mandar al servidor que ya podría salir? Hace falta preguntarlo aparte: [sync] responde bien aunque no haya conexión.
     * No cuentan las que el servidor rechazó ni las que aún esperan su hora.
     */
    fun hasUnsent(): Boolean = store.replaced.isNotEmpty() ||
        store.pending.value.any { Approvals.awaitsSending(it) && it.id !in refused && !isWaitingItsTime(it) }

    /** ¿Sigue la solicitud [id] sin salir porque aún no es su hora? */
    fun isHeld(id: Long): Boolean = store.pending.value.any { it.id == id && Approvals.awaitsSending(it) && isWaitingItsTime(it) }

    private fun isWaitingItsTime(request: ApprovalRequest) = request.sendAfter?.isAfter(now()) == true

    /** Como [sync], y dice si alguna solicitud pasó a aprobada o rechazada con esa consulta (para avisar al usuario, que no la está mirando). */
    suspend fun syncReportingResolved(): Boolean {
        val before = store.pending.value.associate { it.id to it.remote }
        sync()
        return store.pending.value.any { it.mode == ApprovalMode.PARTNER && it.remote in RESOLVED && before[it.id] != it.remote }
    }

    private suspend fun send(request: ApprovalRequest): ApiResult<Unit> {
        val deviceId = account.deviceId ?: return ApiResult.Failure(ApiError.Http(0, "Este teléfono aún no está registrado en tu cuenta."))
        // El compañero solo ve qué quieres hacer, no el contenido del cambio.
        return api.createRequest(deviceId, request.actionId, Approvals.describe(request.actionKey))
            .map { remoteId ->
                if (store.pending.value.any { it.id == request.id }) {
                    store.setRemote(request.id, remoteId, RemoteStatus.WAITING)
                } else {
                    // Se sustituyó o se canceló mientras salía: en el servidor no puede quedarse viva.
                    store.addReplaced(request.copy(remoteId = remoteId, remote = RemoteStatus.WAITING))
                }
            }
            .also { if (it is ApiResult.Failure && !it.error.retryable && it.error != ApiError.SessionExpired) refused[request.id] = it }
    }

    private suspend fun refresh(request: ApprovalRequest): ApiResult<Unit> {
        val remoteId = request.remoteId ?: return ApiResult.Ok(Unit)
        return when (val result = api.request(remoteId)) {
            is ApiResult.Ok -> {
                if (result.value != request.remote) store.setRemote(request.id, null, result.value)
                ApiResult.Ok(Unit)
            }
            is ApiResult.Failure ->
                if (result.error.isRequestUnknown) {
                    store.setRemote(request.id, null, RemoteStatus.EXPIRED)
                    ApiResult.Ok(Unit)
                } else {
                    result
                }
        }
    }

    /** Gasta la aprobación en el servidor. Hay que hacerlo antes de aplicar el cambio: si no se puede, no se aplica. */
    suspend fun consume(request: ApprovalRequest): ApiResult<Unit> {
        val remoteId = request.remoteId ?: return ApiResult.Failure(ApiError.Http(0, "Esta solicitud no se envió al compañero."))
        return api.consumeRequest(remoteId)
    }

    /**
     * Retira la solicitud del servidor si estaba esperando, para que el enlace del correo deje de valer. Devuelve el resultado: sin conexión
     * la solicitud sigue viva en el servidor y quien llama no debe darla por cancelada.
     */
    suspend fun cancel(request: ApprovalRequest): ApiResult<Unit> {
        refused -= request.id
        val remoteId = request.remoteId ?: return ApiResult.Ok(Unit)
        return if (request.remote == RemoteStatus.WAITING) api.cancelRequest(remoteId) else ApiResult.Ok(Unit)
    }
}
