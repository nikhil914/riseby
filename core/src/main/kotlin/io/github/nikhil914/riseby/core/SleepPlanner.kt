package io.github.nikhil914.riseby.core

import java.time.Duration
import java.time.LocalDateTime

data class Bedtime(val cycles: Int, val at: LocalDateTime) {
    val sleepMinutes: Int get() = cycles * SleepPlanner.CYCLE_MINUTES
}

object SleepPlanner {
    const val CYCLE_MINUTES = 90
    const val FALL_ASLEEP_MINUTES = 15

    fun bedtimes(wake: LocalDateTime, cycles: List<Int> = listOf(6, 5, 4)): List<Bedtime> =
        cycles.map { n -> Bedtime(n, wake.minusMinutes((n * CYCLE_MINUTES + FALL_ASLEEP_MINUTES).toLong())) }

    /** Sleep you get if you lie down at [now] and wake at [wake], after the time it takes to fall asleep. */
    fun sleepIfNow(now: LocalDateTime, wake: LocalDateTime): Duration {
        val d = Duration.between(now.plusMinutes(FALL_ASLEEP_MINUTES.toLong()), wake)
        return if (d.isNegative) Duration.ZERO else d
    }

    fun bedtimeReminder(wake: LocalDateTime, targetSleepMinutes: Int): LocalDateTime =
        wake.minusMinutes((targetSleepMinutes + FALL_ASLEEP_MINUTES).toLong())
}
