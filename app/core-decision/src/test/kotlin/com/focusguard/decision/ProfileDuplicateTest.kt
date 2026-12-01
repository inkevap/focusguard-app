package com.focusguard.decision

import com.focusguard.model.Profile
import com.focusguard.model.ScheduleInterval
import com.focusguard.model.WebRule
import java.time.DayOfWeek
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileDuplicateTest {
    @Test fun laCopiaNaceApagadaSinPausaYConLoMismo() {
        val original = Profile(
            id = 7, title = "Noche", apps = setOf("a.b"), webs = listOf(WebRule("reddit.com")),
            intervals = listOf(ScheduleInterval(DayOfWeek.MONDAY, 60, 120)), pausedUntil = Instant.ofEpochSecond(100),
        )
        assertEquals(
            original.copy(id = 0, title = "Noche (copia)", enabled = false, pausedUntil = null),
            ProfileDuplicate.of(original),
        )
    }
}
