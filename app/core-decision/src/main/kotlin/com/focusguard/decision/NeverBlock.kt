package com.focusguard.decision

import com.focusguard.model.BlockDecision

/** Lo que el sistema dice ahora sobre quién atiende el inicio, el teclado y las llamadas. */
data class SystemRoles(
    /** Lanzador por defecto; null o «android» (el selector del sistema) si no hay ninguno elegido. */
    val defaultHome: String? = null,
    /** Apps de fábrica con pantalla de inicio: la del fabricante sigue pintando los recientes aunque no sea la elegida. */
    val systemHomes: Set<String> = emptySet(),
    /** Teclado en uso, como paquete o como `paquete/servicio`. */
    val defaultKeyboard: String? = null,
    val defaultDialer: String? = null,
)

/**
 * Paquetes que nunca se bloquean (ESPECIFICACION 2.1): la propia app, teléfono, sistema, teclado y lanzador. Una app instalada por el
 * usuario no entra por declarar una pantalla de inicio: tiene que ser la elegida.
 */
object NeverBlock {
    /** El selector de inicio cuando no hay lanzador por defecto: no es intocable en general, pero en «permitir solo esto» tampoco se bloquea. */
    const val CHOOSER = "android"
    private val fixed = setOf(SensitiveScreens.SYSTEM_UI, "com.android.phone", "com.android.emergency")

    fun packages(own: String, roles: SystemRoles): Set<String> = fixed + own + roles.systemHomes +
        listOfNotNull(roles.defaultHome?.takeIf { it != CHOOSER }, roles.defaultKeyboard?.substringBefore('/'), roles.defaultDialer)

    /**
     * Antes de dar por bueno un bloqueo se vuelve a preguntar quién es intocable: el lanzador o el marcador cambian sin avisar, y
     * bloquear el lanzador en uso deja el teléfono sin salida. [current] solo se consulta si [decision] bloquea.
     */
    fun confirm(decision: BlockDecision, packageName: String, current: () -> Set<String>): BlockDecision =
        if (decision is BlockDecision.Block && packageName in current()) BlockDecision.Allow else decision
}
