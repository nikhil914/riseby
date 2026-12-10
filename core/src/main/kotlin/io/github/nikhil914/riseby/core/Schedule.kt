package io.github.nikhil914.riseby.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

object Schedule {

    /**
     * Next time the alarm should ring strictly after [now].
     * Occurrences at or before [handledThrough] are skipped (already confirmed awake, or skipped by the user).
     */
    fun nextTrigger(
        time: LocalTime,
        repeatDays: Set<DayOfWeek>,
        date: LocalDate?,
        handledThrough: LocalDateTime?,
        now: LocalDateTime,
    ): LocalDateTime? {
        if (repeatDays.isEmpty()) {
            val at = LocalDateTime.of(date ?: return null, time)
            if (!at.isAfter(now)) return null
            if (handledThrough != null && !at.isAfter(handledThrough)) return null
            return at
        }
        val today = now.toLocalDate()
        for (i in 0..14L) {
            val d = today.plusDays(i)
            if (d.dayOfWeek !in repeatDays) continue
            val at = LocalDateTime.of(d, time)
            if (!at.isAfter(now)) continue
            if (handledThrough != null && !at.isAfter(handledThrough)) continue
            return at
        }
        return null
    }
}

sealed interface SnoozeDecision {
    data class Allowed(val at: LocalDateTime, val remaining: Int) : SnoozeDecision
    data class Denied(val reason: String) : SnoozeDecision
}

object SnoozePolicy {

    /** Minimum minutes left between the last snooze ring and leaving the house. */
    const val SAFETY_MARGIN_MINUTES = 10

    /**
     * Latest moment a snooze may ring for an occurrence, or null when the alarm has no deadline.
     * deadline = occurrence + deadlineOffset; you must be up by deadline - commute - margin.
     */
    fun latestSafe(occurrence: LocalDateTime, deadlineOffsetMinutes: Int, commuteMinutes: Int): LocalDateTime? {
        if (deadlineOffsetMinutes <= 0) return null
        return occurrence.plusMinutes((deadlineOffsetMinutes - commuteMinutes - SAFETY_MARGIN_MINUTES).toLong())
    }

    fun decide(
        snoozesUsed: Int,
        maxSnoozes: Int,
        snoozeMinutes: Int,
        now: LocalDateTime,
        latestSafe: LocalDateTime?,
    ): SnoozeDecision {
        if (maxSnoozes <= 0) return SnoozeDecision.Denied("Snooze is off for this alarm")
        if (snoozesUsed >= maxSnoozes) return SnoozeDecision.Denied("No snoozes left")
        val at = now.plusMinutes(snoozeMinutes.toLong()).withNano(0)
        if (latestSafe != null && at.isAfter(latestSafe)) {
            return SnoozeDecision.Denied("Snoozing now would make you late")
        }
        return SnoozeDecision.Allowed(at, maxSnoozes - snoozesUsed - 1)
    }
}
