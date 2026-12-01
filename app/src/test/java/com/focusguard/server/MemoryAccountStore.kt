package com.focusguard.server

/** Almacén en memoria para las pruebas. */
class MemoryAccountStore : AccountStore {
    override var accessToken: String? = null
        private set
    override var refreshToken: String? = null
        private set
    override var email: String? = null
        private set
    override val deviceId: String? get() = values[DeviceSlots.CURRENT]

    private val values = HashMap<String, String?>()
    private val devices = DeviceSlots({ values[it] }, { key, value -> values[key] = value })

    override fun saveSession(email: String?, accessToken: String, refreshToken: String) {
        if (email != null) devices.switch(from = this.email, to = email)
        this.email = email
        saveTokens(accessToken, refreshToken)
    }

    override fun saveTokens(accessToken: String, refreshToken: String) {
        this.accessToken = accessToken
        this.refreshToken = refreshToken
    }

    override fun saveDeviceId(id: String?) {
        values[DeviceSlots.CURRENT] = id
    }

    override val hasSession: Boolean get() = accessToken != null

    override fun expireSession() {
        accessToken = null
        refreshToken = null
    }

    override fun clearSession() {
        accessToken = null
        refreshToken = null
        devices.switch(from = email, to = null)
        values.remove(DeviceSlots.CURRENT)
        email = null
    }
}
