package com.focusguard.decision

import com.focusguard.model.BlockDecision
import com.focusguard.model.ForegroundState
import com.focusguard.model.LimitKind
import com.focusguard.model.LimitPeriod
import com.focusguard.model.Profile
import com.focusguard.model.ProfileUsage
import com.focusguard.model.ScheduleInterval
import com.focusguard.model.UsageLimit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Cambiar de zona horaria no puede dejar sin efecto un límite diario o semanal ni reiniciar su uso. */
class ZoneChangeTest {

    private val home = ZoneOffset.UTC
    private val ahead = ZoneOffset.ofHours(12)
    private val behind = ZoneOffset.ofHours(-12)
    private val now = Instant.parse("2026-10-28T12:00:00Z") // miércoles
    private val limit = UsageLimit(LimitKind.TIME, 30)

    private fun local(at: Instant, zone: ZoneId) = LocalDateTime.ofInstant(at, zone)

    private fun start(at: Instant, zone: ZoneId, period: LimitPeriod = LimitPeriod.DAILY, dayStart: Int = 0) =
        Periods.startMs(period, local(at, zone), dayStart, zone)

    private fun spent(at: Instant, zone: ZoneId) = ProfileUsage(periodStartMs = start(at, zone), timeMs = 40 * 60_000L, opens = 5)

    @Test fun elDeciderLeeLaZonaEnCadaDecision() {
        var zone: ZoneId = home
        val decider = BlockDecider(neverBlock = emptySet(), zone = { zone })
        // De 20:00 a 23:00: a las 12:00 UTC no toca; en UTC+9 son las 21:00.
        val profile = Profile(id = 1, title = "Noche", apps = setOf("a.b"), intervals = listOf(ScheduleInterval(DayOfWeek.WEDNESDAY, 20 * 60, 23 * 60)))
        val state = ForegroundState("a.b")
        assertEquals(BlockDecision.Allow, decider.decide(state, listOf(profile), now))
        zone = ZoneOffset.ofHours(9)
        assertIs<BlockDecision.Block>(decider.decide(state, listOf(profile), now))
    }

    @Test fun unLimiteAgotadoSigueAgotadoAlCambiarDeZona() {
        for (zone in listOf(ahead, behind)) {
            assertTrue(LimitEvaluator.isExhausted(limit, spent(now, home), now.toEpochMilli(), local(now, zone), zone = zone), "$zone")
        }
    }

    @Test fun elUsoSeConservaAlCambiarDeZonaEnLosDosSentidosYSeGuardaElInicioNuevo() {
        for (zone in listOf(ahead, behind)) {
            val moved = start(now, zone)
            val after = UsageAccumulator.tick(spent(now, home), now.toEpochMilli(), false, moved, LimitPeriod.DAILY)
            assertEquals(40 * 60_000L, after.timeMs, "$zone")
            assertEquals(5, after.opens)
            assertEquals(moved, after.periodStartMs)
        }
    }

    @Test fun elDiaSiguienteDeVerdadSiReinicia() {
        for (zone in listOf(ahead, behind)) {
            val moved = UsageAccumulator.tick(spent(now, home), now.toEpochMilli(), false, start(now, zone), LimitPeriod.DAILY)
            val tomorrow = now.plusSeconds(86_400)
            val next = UsageAccumulator.tick(moved, tomorrow.toEpochMilli(), false, start(tomorrow, zone), LimitPeriod.DAILY)
            assertEquals(0, next.timeMs, "$zone")
            assertEquals(0, next.opens)
        }
    }

    @Test fun losDiasDeCambioDeHoraNoSonElMismoPeriodo() {
        val madrid = ZoneId.of("Europe/Madrid")
        // 29-03-2026 dura 23 h y 25-10-2026 dura 25 h.
        for ((day, hours) in listOf("2026-03-29" to 23L, "2026-10-25" to 25L)) {
            val noon = LocalDate.parse(day).atTime(12, 0)
            val a = Periods.startMs(LimitPeriod.DAILY, noon, 0, madrid)
            val b = Periods.startMs(LimitPeriod.DAILY, noon.plusDays(1), 0, madrid)
            assertEquals(hours * 3_600_000, b - a)
            assertFalse(Periods.samePeriod(a, b, b, LimitPeriod.DAILY))
        }
    }

    @Test fun laToleranciaEsDeCatorceHorasSoloEnDiarioYSemanal() {
        val base = start(now, home)
        val hour = 3_600_000L
        val muchLater = base + 200 * hour
        for (period in listOf(LimitPeriod.DAILY, LimitPeriod.WEEKLY)) {
            assertTrue(Periods.samePeriod(base, base + 14 * hour, muchLater, period))
            assertTrue(Periods.samePeriod(base, base - 14 * hour, muchLater, period))
            assertFalse(Periods.samePeriod(base, base + 14 * hour + 1, muchLater, period))
        }
        assertTrue(Periods.samePeriod(base, base, muchLater, LimitPeriod.HOURLY))
        assertFalse(Periods.samePeriod(base, base + hour, base + hour, LimitPeriod.HOURLY))
    }

    @Test fun cruzarLaMedianocheCambiandoDeZonaNoReiniciaElUso() {
        // A las 22:30 en UTC, pasar a UTC+2 pone el reloj en las 00:30 del día siguiente.
        val night = Instant.parse("2026-10-28T22:30:00Z")
        val east = ZoneOffset.ofHours(2)
        val stored = spent(night, home)
        val moved = UsageAccumulator.tick(stored, night.toEpochMilli(), false, start(night, east), LimitPeriod.DAILY)
        assertEquals(40 * 60_000L, moved.timeMs)
        assertEquals(stored.periodStartMs, moved.periodStartMs)
        assertTrue(LimitEvaluator.isExhausted(limit, moved, night.toEpochMilli(), local(night, east), zone = east))
        // Cuando de verdad ha pasado el día, reinicia.
        val later = night.plusSeconds(3_600)
        assertEquals(0, UsageAccumulator.tick(moved, later.toEpochMilli(), false, start(later, east), LimitPeriod.DAILY).timeMs)
    }

    @Test fun volverAUnaZonaDelDiaAnteriorTampocoReinicia() {
        val early = Instant.parse("2026-10-28T01:00:00Z")
        val west = ZoneOffset.ofHours(-5)
        val after = UsageAccumulator.tick(spent(early, home), early.toEpochMilli(), false, start(early, west), LimitPeriod.DAILY)
        assertEquals(40 * 60_000L, after.timeMs)
    }

    @Test fun laSemanaTambienSeConservaYLaSiguienteReinicia() {
        val stored = ProfileUsage(periodStartMs = start(now, home, LimitPeriod.WEEKLY), timeMs = 1_000)
        val same = UsageAccumulator.tick(stored, now.toEpochMilli(), false, start(now, ahead, LimitPeriod.WEEKLY), LimitPeriod.WEEKLY)
        assertEquals(1_000, same.timeMs)
        val later = now.plusSeconds(7 * 86_400)
        assertEquals(0, UsageAccumulator.tick(same, later.toEpochMilli(), false, start(later, ahead, LimitPeriod.WEEKLY), LimitPeriod.WEEKLY).timeMs)
    }

    @Test fun moverUnPocoElInicioDelDiaTampocoReiniciaElUso() {
        val moved = UsageAccumulator.tick(spent(now, home), now.toEpochMilli(), false, start(now, home, dayStart = 4 * 60), LimitPeriod.DAILY)
        assertEquals(40 * 60_000L, moved.timeMs)
    }

    @Test fun elAvisoDeLimiteCercanoSobreviveAlCambioDeZona() {
        val profile = Profile(id = 1, title = "Redes", apps = setOf("a.b"), limit = limit)
        val usage = mapOf(1L to ProfileUsage(periodStartMs = start(now, home), timeMs = 27 * 60_000L))
        val notices = Notices.due(listOf(profile), usage, now, local(now, ahead), NoticeSettings(), zone = ahead)
        assertTrue(notices.any { it.kind == NoticeKind.LIMIT_NEARING })
    }

    @Test fun elUsoContadoSinPoderLeerLaBaseSeSumaAlGuardado() {
        val day = start(now, home)
        val stored = ProfileUsage(periodStartMs = day, timeMs = 60_000, opens = 2, continuousMs = 10_000, lastActiveMs = day + 1_000)
        val live = ProfileUsage(periodStartMs = day, timeMs = 5_000, opens = 1, continuousMs = 5_000, lastActiveMs = day + 20_000)
        val merged = UsageAccumulator.merge(stored, live, day + 30_000, LimitPeriod.DAILY)
        assertEquals(65_000, merged.timeMs)
        assertEquals(3, merged.opens)
        assertEquals(15_000, merged.continuousMs)
        assertEquals(day + 20_000, merged.lastActiveMs)
        // Lo guardado de otro día no se suma.
        assertEquals(live, UsageAccumulator.merge(stored.copy(periodStartMs = day - 86_400_000), live, day + 30_000, LimitPeriod.DAILY))
        // Sin haber usado nada mientras tanto, queda lo guardado.
        val idle = UsageAccumulator.merge(stored, ProfileUsage(periodStartMs = day), day + 30_000, LimitPeriod.DAILY)
        assertEquals(stored.copy(inUse = false), idle)
    }
}
