package com.focusguard.server

/** Sesión del servidor y datos de la cuenta en este teléfono. */
interface AccountStore {
    val accessToken: String?
    val refreshToken: String?
    val email: String?
    val deviceId: String?

    /** Hay tokens guardados. Barato: no descifra nada. */
    val hasSession: Boolean

    fun saveSession(email: String?, accessToken: String, refreshToken: String)

    fun saveTokens(accessToken: String, refreshToken: String)

    fun saveDeviceId(id: String?)

    /** La sesión dejó de valer (el servidor ya no renueva el token): se olvidan los tokens pero se conserva el dispositivo, para no duplicarlo al volver a entrar. */
    fun expireSession()

    /**
     * Cierre de sesión hecho por el usuario: olvida tokens y correo. [deviceId] queda en null, pero se recuerda de qué cuenta era
     * ([DeviceSlots]) para que esa misma cuenta lo recupere al volver a entrar.
     */
    fun clearSession()
}

/**
 * Qué dispositivo tiene cada cuenta en este teléfono. La misma cuenta reutiliza el suyo: uno nuevo dejaría el anterior en el servidor y
 * su compañero recibiría para siempre «dejó de dar señales». Otra cuenta usa uno propio.
 */
internal class DeviceSlots(private val read: (String) -> String?, private val write: (String, String?) -> Unit) {
    /** Pasa de la cuenta [from] a [to] (null = ninguna): guarda el dispositivo de la primera y pone en [CURRENT] el de la segunda. */
    fun switch(from: String?, to: String?) {
        if (from == to) return
        val current = read(CURRENT)
        if (from != null && current != null) write("$CURRENT:$from", current)
        write(CURRENT, to?.let { read("$CURRENT:$it") })
    }

    companion object {
        const val CURRENT = "device"
    }
}
