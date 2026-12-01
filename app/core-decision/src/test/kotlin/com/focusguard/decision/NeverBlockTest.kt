package com.focusguard.decision

import com.focusguard.model.BlockDecision
import com.focusguard.model.ForegroundState
import com.focusguard.model.Profile
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NeverBlockTest {

    private val since = Instant.ofEpochSecond(1_000)
    private val now = Instant.ofEpochSecond(5_000)
    private val roles = SystemRoles(
        defaultHome = "com.nuevo.lanzador",
        systemHomes = setOf("com.fabrica.lanzador"),
        defaultKeyboard = "com.nuevo.teclado/.Servicio",
        defaultDialer = "com.nuevo.marcador",
    )

    /** Las dos reglas de apps nuevas a la vez: la del perfil y el bloqueo temporal. */
    private fun decide(packageName: String, roles: SystemRoles = this.roles) =
        BlockDecider(NeverBlock.packages("com.focusguard", roles), ZoneOffset.UTC).decide(
            ForegroundState(packageName, installedAt = since.plusSeconds(60)),
            listOf(Profile(1, "Juegos", "", addNewAppsSince = since)),
            now,
            newAppUntil = now.plusSeconds(60),
        )

    @Test
    fun `el lanzador, el teclado y el marcador en uso no se bloquean aunque sean nuevos`() {
        listOf("com.nuevo.lanzador", "com.nuevo.teclado", "com.nuevo.marcador", "com.fabrica.lanzador", "com.focusguard")
            .forEach { assertEquals(BlockDecision.Allow, decide(it), it) }
    }

    @Test
    fun `una app nueva con pantalla de inicio que no es la elegida se bloquea`() {
        assertTrue(decide("com.otro.lanzador") is BlockDecision.Block)
        // Sin lanzador elegido sale el selector del sistema: nadie queda exento por eso.
        assertFalse("android" in NeverBlock.packages("com.focusguard", roles.copy(defaultHome = "android")))
        assertTrue(decide("com.nuevo.lanzador", roles.copy(defaultHome = "android")) is BlockDecision.Block)
    }

    @Test
    fun `un cambio de lanzador sin instalar nada se ve antes de bloquear`() {
        val stale = decide("com.otro.lanzador")
        val fresh = { NeverBlock.packages("com.focusguard", roles.copy(defaultHome = "com.otro.lanzador")) }
        assertEquals(BlockDecision.Allow, NeverBlock.confirm(stale, "com.otro.lanzador", fresh))
        assertEquals(stale, NeverBlock.confirm(stale, "com.otro.lanzador") { emptySet() })
    }

    @Test
    fun `si no se bloquea no se pregunta al sistema`() {
        assertEquals(BlockDecision.Allow, NeverBlock.confirm(BlockDecision.Allow, "com.app") { error("no debe consultarse") })
    }
}
