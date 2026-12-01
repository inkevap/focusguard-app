package com.focusguard.decision

/** Apps ignoradas (A14): ningún perfil las bloquea (Ayúdame y Dormir, solo si así se elige) ni salen en las estadísticas. El filtro de contenido adulto sigue actuando. */
object IgnoredApps {

    /** Las que de verdad se ignoran de [chosen]: un navegador nunca, o con él se saltaría el bloqueo de webs. */
    fun effective(chosen: Set<String>, isBrowser: (String) -> Boolean): Set<String> = chosen.filterNotTo(mutableSetOf(), isBrowser)

    /** Para guardar en una solicitud de aprobación las que se quieren añadir. */
    fun encode(packages: Set<String>): String = packages.sorted().joinToString(",")

    /** Null si no hay ninguna: una solicitud así no se aplica. */
    fun decode(text: String): Set<String>? = text.split(',').filter { it.isNotEmpty() }.toSet().takeIf { it.isNotEmpty() }
}
