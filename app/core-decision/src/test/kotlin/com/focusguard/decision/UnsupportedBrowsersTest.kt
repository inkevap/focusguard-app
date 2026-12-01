package com.focusguard.decision

import com.focusguard.model.BlockDecision
import com.focusguard.model.BlockReason
import com.focusguard.model.ForegroundState
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnsupportedBrowsersTest {

    private val policy = UnsupportedBrowserPolicy(enabled = true, exceptions = setOf("com.excepcion"))

    @Test
    fun `solo se bloquea lo que abre webs, no se lee y no es excepcion`() {
        assertTrue(policy.blocks("com.raro", readable = false) { true })
        assertFalse(policy.blocks("com.legible", readable = true) { true })
        assertFalse(policy.blocks("com.excepcion", readable = false) { true })
        assertFalse(policy.blocks("com.notas", readable = false) { false })
        assertFalse(UnsupportedBrowserPolicy().blocks("com.raro", readable = false) { true })
    }

    @Test
    fun `el decisor lo bloquea entero salvo lo que nunca se bloquea`() {
        val decider = BlockDecider(setOf("com.propia"), ZoneOffset.UTC)
        fun decide(pkg: String) = decider.decide(ForegroundState(pkg), emptyList(), Instant.EPOCH, unsupportedBrowser = { true })
        assertEquals(BlockDecision.Block(BlockReason.UNSUPPORTED_BROWSER, 0, "com.raro"), decide("com.raro"))
        assertEquals(BlockDecision.Allow, decide("com.propia"))
    }

    @Test
    fun `apagarlo o anadir excepciones lo debilita, quitarlas o encenderlo no`() {
        assertTrue(Weakening.unsupportedBrowsersWeakened(policy, policy.copy(enabled = false)))
        assertTrue(Weakening.unsupportedBrowsersWeakened(policy, policy.copy(exceptions = policy.exceptions + "com.otra")))
        assertFalse(Weakening.unsupportedBrowsersWeakened(policy, policy.copy(exceptions = emptySet())))
        assertFalse(Weakening.unsupportedBrowsersWeakened(UnsupportedBrowserPolicy(), policy))
    }

    @Test
    fun `lo guardado se vuelve a leer`() {
        listOf(UnsupportedBrowserPolicy(), policy).forEach { assertEquals(it, UnsupportedBrowserPolicy.decode(it.encode())) }
        assertNull(UnsupportedBrowserPolicy.decode("otra cosa"))
    }
}
