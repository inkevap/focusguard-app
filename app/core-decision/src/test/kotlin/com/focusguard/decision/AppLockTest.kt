package com.focusguard.decision

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AppLockTest {
    @Test fun elPatronPideCuatroPuntosDistintosDelTablero() {
        assertTrue(UnlockPattern.isValid(listOf(0, 1, 2, 5)))
        assertFalse(UnlockPattern.isValid(listOf(0, 1, 2)))
        assertFalse(UnlockPattern.isValid(listOf(0, 1, 2, 1)))
        assertFalse(UnlockPattern.isValid(listOf(0, 1, 2, 9)))
        assertNotEquals(UnlockPattern.encode(listOf(0, 1, 2, 5)), UnlockPattern.encode(listOf(5, 2, 1, 0)))
        assertEquals("0-1-2-5", UnlockPattern.encode(listOf(0, 1, 2, 5)))
    }

    @Test fun elCodigoDelCorreoSoloDejaCambiarElPinSiNadaDependeDeEl() {
        assertTrue(PinRecovery.canReset(strictEnabled = false, strictExitPending = false, anyProfileLocked = false))
        assertFalse(PinRecovery.canReset(true, false, false))
        assertFalse(PinRecovery.canReset(false, true, false))
        assertFalse(PinRecovery.canReset(false, false, true))
    }
}
