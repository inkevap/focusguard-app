package com.focusguard.decision

import com.focusguard.model.LimitPeriod
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/**
 * Límites de los periodos de uso. El día lógico empieza a la hora configurada (E17),
 * por ejemplo a las 04:00: a las 02:00 todavía es "ayer". No tiene en cuenta cambios de hora de verano.
 */
object Periods {

    fun start(period: LimitPeriod, now: LocalDateTime, dayStartMinute: Int = 0): LocalDateTime {
        val logicalDate = now.minusMinutes(dayStartMinute.toLong()).toLocalDate()
        return when (period) {
            LimitPeriod.HOURLY -> now.withMinute(0).withSecond(0).withNano(0)
            LimitPeriod.DAILY -> logicalDate.atStartOfDay().plusMinutes(dayStartMinute.toLong())
            LimitPeriod.WEEKLY ->
                logicalDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay().plusMinutes(dayStartMinute.toLong())
        }
    }

    /** Como [start], en milisegundos desde 1970, que es como se guarda en el uso acumulado. */
    fun startMs(period: LimitPeriod, now: LocalDateTime, dayStartMinute: Int = 0, zone: ZoneId = ZoneId.systemDefault()): Long =
        start(period, now, dayStartMinute).atZone(zone).toInstant().toEpochMilli()

    /**
     * El inicio con el que se sigue contando si el guardado con el uso y el vigente son el mismo periodo, o null si empezó otro.
     * Al cambiar de zona horaria (o mover el inicio del día) el mismo día pasa a empezar en otro instante: en el diario y el semanal,
     * si difieren hasta 14 h se sigue con el inicio nuevo. Con una diferencia mayor solo empieza otro periodo si además ha pasado casi
     * un periodo entero de tiempo real (23 h o 167 h, por el cambio de hora); si no, es un cambio de zona que cruzó la medianoche y
     * se conserva el inicio guardado.
     */
    fun carriedStart(storedStartMs: Long, currentStartMs: Long, nowMs: Long, period: LimitPeriod): Long? {
        if (storedStartMs == currentStartMs) return currentStartMs
        val minLengthMs = when (period) {
            LimitPeriod.HOURLY -> return null
            LimitPeriod.DAILY -> 23 * HOUR_MS
            LimitPeriod.WEEKLY -> 167 * HOUR_MS
        }
        if (abs(storedStartMs - currentStartMs) <= TOLERANCE_MS) return currentStartMs
        // Un inicio guardado más de dos días por delante no lo explica ninguna zona horaria: no se arrastra.
        return storedStartMs.takeIf { nowMs - storedStartMs in -48 * HOUR_MS until minLengthMs }
    }

    fun samePeriod(storedStartMs: Long, currentStartMs: Long, nowMs: Long, period: LimitPeriod): Boolean =
        carriedStart(storedStartMs, currentStartMs, nowMs, period) != null

    private const val HOUR_MS = 3_600_000L
    private const val TOLERANCE_MS = 14 * HOUR_MS

    /** Cuándo se reinicia el contador (para la cuenta atrás de la pantalla de bloqueo). */
    fun nextReset(period: LimitPeriod, now: LocalDateTime, dayStartMinute: Int = 0): LocalDateTime {
        val start = start(period, now, dayStartMinute)
        return when (period) {
            LimitPeriod.HOURLY -> start.plusHours(1)
            LimitPeriod.DAILY -> start.plusDays(1)
            LimitPeriod.WEEKLY -> start.plusWeeks(1)
        }
    }
}
