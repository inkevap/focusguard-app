package com.focusguard.decision

/** H9: patrón de 3×3 como alternativa al PIN para entrar en la app. Los puntos van de 0 a 8, por filas. */
object UnlockPattern {
    const val SIDE = 3
    const val MIN_DOTS = 4

    fun isValid(dots: List<Int>) = dots.size >= MIN_DOTS && dots.distinct().size == dots.size && dots.all { it in 0 until SIDE * SIDE }

    /** El texto del que se guarda el hash; el orden de los puntos cuenta. */
    fun encode(dots: List<Int>) = dots.joinToString("-")
}

/** H9: qué permite el código que llega al correo cuando se olvida el PIN o el patrón. */
object PinRecovery {
    /**
     * El código siempre sirve para entrar en la app. Poner un PIN o patrón nuevo, solo si ninguna protección depende del actual: ese PIN es
     * el mismo del modo estricto y de los candados, y recuperarlo por correo no puede ser una forma de salir de ellos.
     */
    fun canReset(strictEnabled: Boolean, strictExitPending: Boolean, anyProfileLocked: Boolean) =
        !strictEnabled && !strictExitPending && !anyProfileLocked
}
