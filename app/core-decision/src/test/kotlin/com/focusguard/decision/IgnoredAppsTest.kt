package com.focusguard.decision

import com.focusguard.model.BlockDecision
import com.focusguard.model.ForegroundState
import com.focusguard.model.Profile
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IgnoredAppsTest {

    @Test
    fun `ningun perfil bloquea una app ignorada`() {
        val decider = BlockDecider(emptySet(), ZoneOffset.UTC)
        val profiles = listOf(Profile(1, "Todo", "", apps = setOf("com.juego", "com.otra")))
        fun decide(pkg: String) = decider.decide(ForegroundState(pkg), profiles, Instant.EPOCH, ignored = setOf("com.juego"))
        assertEquals(BlockDecision.Allow, decide("com.juego"))
        assertTrue(decide("com.otra") is BlockDecision.Block)
    }

    @Test
    fun `en Ayudame y Dormir una ignorada solo queda libre si se elige`() {
        val decider = BlockDecider(emptySet(), ZoneOffset.UTC)
        val panic = listOf(Profile.panic(until = Instant.EPOCH.plusSeconds(60)))
        val normal = listOf(Profile(1, "Todo", "", apps = setOf("com.juego")))
        fun decide(profiles: List<Profile>, inPanic: Boolean) = decider.decide(
            ForegroundState("com.juego"), profiles, Instant.EPOCH, ignored = setOf("com.juego"), ignoredInPanic = inPanic,
        )
        assertEquals(BlockDecision.Allow, decide(panic, true))
        assertTrue(decide(panic, false) is BlockDecision.Block)
        assertEquals(BlockDecision.Allow, decide(normal, false))
    }

    @Test
    fun `un navegador no se ignora aunque este en la lista`() {
        assertEquals(setOf("com.juego"), IgnoredApps.effective(setOf("com.juego", "com.navegador")) { it == "com.navegador" })
    }

    @Test
    fun `las anadidas se guardan y se vuelven a leer`() {
        assertEquals(setOf("a", "b"), IgnoredApps.decode(IgnoredApps.encode(setOf("b", "a"))))
        assertNull(IgnoredApps.decode(""))
    }
}
