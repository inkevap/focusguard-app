package com.focusguard.decision

import com.focusguard.model.BlockDecision
import com.focusguard.model.BlockMode
import com.focusguard.model.ForegroundState
import com.focusguard.model.Profile
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutoAddAppsTest {

    private val since = Instant.ofEpochSecond(1_000)
    private val profile = Profile(1, "Juegos", "", addNewAppsSince = since)
    private val decider = BlockDecider(emptySet(), ZoneOffset.UTC)

    private fun blocks(profile: Profile, installedAt: Instant?) =
        decider.decide(ForegroundState("com.nueva", installedAt = installedAt), listOf(profile), Instant.ofEpochSecond(5_000)) is BlockDecision.Block

    @Test
    fun `solo entran las apps instaladas desde que se activo`() {
        assertTrue(blocks(profile, since))
        assertTrue(blocks(profile, since.plusSeconds(60)))
        assertFalse(blocks(profile, since.minusSeconds(1)))
        assertFalse(blocks(profile, null))
        assertFalse(blocks(profile.copy(addNewAppsSince = null), since.plusSeconds(60)))
        // En «permitir solo esto» no pinta nada: la app nueva ya está fuera de lo permitido.
        assertNull(ProfileTargets.listed(profile.copy(mode = BlockMode.ALLOW_ONLY), ForegroundState("com.nueva", installedAt = since)))
    }

    @Test
    fun `quitar la opcion o retrasar su fecha debilita, ponerla no`() {
        assertEquals(listOf(Weakening.ACTION_AUTO_ADD_APPS), Weakening.of(profile, profile.copy(addNewAppsSince = null)))
        assertEquals(listOf(Weakening.ACTION_AUTO_ADD_APPS), Weakening.of(profile, profile.copy(addNewAppsSince = since.plusSeconds(1))))
        assertEquals(emptyList(), Weakening.of(profile.copy(addNewAppsSince = null), profile))
    }

    @Test
    fun `al traer un perfil de una copia la opcion cuenta desde ese momento`() {
        val now = Instant.ofEpochSecond(9_000)
        val restored = RestorePolicy.imported(profile.copy(pausedUntil = now), now)
        assertEquals(profile.copy(id = 0, addNewAppsSince = now), restored)
        assertNull(RestorePolicy.imported(profile.copy(addNewAppsSince = null), now).addNewAppsSince)
    }
}
