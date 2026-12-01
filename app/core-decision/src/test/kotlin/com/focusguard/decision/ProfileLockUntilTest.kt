package com.focusguard.decision

import com.focusguard.model.ExitContext
import com.focusguard.model.ExitRequest
import com.focusguard.model.ProfileLock
import com.focusguard.model.StrictAction
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileLockUntilTest {
    private val now = Instant.parse("2026-03-02T20:00:00Z")

    @Test fun duraHastaLaProximaVezQueElRelojMarqueEsaHora() {
        assertEquals(Instant.parse("2026-03-02T22:30:00Z"), ProfileLocks.lockUntil(now, 22 * 60 + 30, ZoneOffset.UTC).until)
        assertEquals(Instant.parse("2026-03-03T08:00:00Z"), ProfileLocks.lockUntil(now, 8 * 60, ZoneOffset.UTC).until)
        assertEquals(now.plusSeconds(24 * 3600L), ProfileLocks.lockUntil(now, 20 * 60, ZoneOffset.UTC).until)
    }

    @Test fun noSeQuitaAntesNiConElPinNiConElCompaniero() {
        val lock = ProfileLocks.lockUntil(now, 22 * 60, ZoneOffset.UTC)
        val until = lock.until!!
        val request = ExitRequest(StrictAction.Disable, now, partnerApproved = true)
        val context = ExitContext(charging = true, pinCorrect = true, partnerLinked = true)
        val local = LocalDateTime.ofInstant(now, ZoneOffset.UTC)
        assertFalse(ProfileLocks.evaluateExit(lock, request, context, local, until.minusSeconds(1)).satisfied)
        assertTrue(ProfileLocks.isInForce(lock, until.minusSeconds(1)))
        assertFalse(ProfileLocks.isInForce(lock, until))
        assertTrue(ProfileLocks.evaluateExit(lock, request, context, local, until).satisfied)
    }

    @Test fun sinHoraDeFinSigueHastaQueSeQuite() {
        assertTrue(ProfileLocks.isInForce(ProfileLock(emptyList()), now.plusSeconds(10_000_000)))
    }
}
