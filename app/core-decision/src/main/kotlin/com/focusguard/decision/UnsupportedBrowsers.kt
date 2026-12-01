package com.focusguard.decision

/**
 * Navegadores no compatibles (B5): los que abren webs pero cuya barra de direcciones no se sabe leer, así que se saltan el bloqueo
 * de webs. Con esto se bloquean enteros, salvo las [exceptions].
 */
data class UnsupportedBrowserPolicy(val enabled: Boolean = false, val exceptions: Set<String> = emptySet()) {

    /**
     * ¿Se bloquea [packageName]? [readable]: es un navegador que se sabe leer. [opensWeb]: atiende direcciones web cualesquiera;
     * se pregunta al final porque consultar al sistema cuesta.
     */
    fun blocks(packageName: String, readable: Boolean, opensWeb: () -> Boolean): Boolean =
        enabled && !readable && packageName !in exceptions && opensWeb()

    /** Para guardarlo, también en una solicitud de aprobación: «activado|paquete,paquete». */
    fun encode(): String = "$enabled|${exceptions.sorted().joinToString(",")}"

    companion object {
        /** Null si el texto no sale de [encode]: una solicitud con otro contenido no se aplica. */
        fun decode(text: String): UnsupportedBrowserPolicy? {
            val (enabled, list) = text.split('|', limit = 2).takeIf { it.size == 2 } ?: return null
            return UnsupportedBrowserPolicy(
                enabled = enabled.toBooleanStrictOrNull() ?: return null,
                exceptions = list.split(',').filter { it.isNotEmpty() }.toSet(),
            )
        }
    }
}
