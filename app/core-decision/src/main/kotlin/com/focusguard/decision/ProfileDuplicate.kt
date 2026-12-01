package com.focusguard.decision

import com.focusguard.model.Profile

/** E13: duplicar un perfil para tener otro horario con las mismas apps y webs. */
object ProfileDuplicate {
    /** Nace apagada (se enciende cuando se haya revisado) y sin pausa: crear la copia no cambia nada de lo que se bloquea ahora. */
    fun of(profile: Profile): Profile = profile.copy(id = 0, title = "${profile.title} (copia)", enabled = false, pausedUntil = null)
}
