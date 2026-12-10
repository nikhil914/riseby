package io.github.nikhil914.riseby.core

import java.time.LocalDateTime

enum class Phase {
    /** Sound is playing. */
    RINGING,

    /** Waiting for a snooze to end. */
    SNOOZED,

    /** Dismissed with the challenge, waiting for the wake-up check. */
    CHECK_PENDING,

    /** Wake-up check is on screen. */
    CHECKING,

    /** Confirmed awake. Nothing rings again for this occurrence. */
    DONE,
}

data class WakeSession(
    val alarmId: Long,
    val occurrence: LocalDateTime,
    val phase: Phase,
    val snoozesUsed: Int = 0,
    val nextEventAt: LocalDateTime? = null,
) {
    val isActive: Boolean get() = phase != Phase.DONE

    fun snooze(at: LocalDateTime): WakeSession {
        check(phase == Phase.RINGING) { "Can only snooze while ringing" }
        return copy(phase = Phase.SNOOZED, snoozesUsed = snoozesUsed + 1, nextEventAt = at)
    }

    fun ringAgain(): WakeSession {
        check(phase != Phase.DONE) { "Session is closed" }
        return copy(phase = Phase.RINGING, nextEventAt = null)
    }

    /** Challenge solved. With a check time the user must still confirm later; without one the session closes. */
    fun dismissed(checkAt: LocalDateTime?): WakeSession {
        check(phase == Phase.RINGING) { "Can only dismiss while ringing" }
        return if (checkAt == null) {
            copy(phase = Phase.DONE, nextEventAt = null)
        } else {
            copy(phase = Phase.CHECK_PENDING, nextEventAt = checkAt)
        }
    }

    /** Check is on screen; if not confirmed by [timeoutAt] the alarm rings again. */
    fun checkStarted(timeoutAt: LocalDateTime): WakeSession {
        check(phase == Phase.CHECK_PENDING) { "No check pending" }
        return copy(phase = Phase.CHECKING, nextEventAt = timeoutAt)
    }

    fun confirmedAwake(): WakeSession = copy(phase = Phase.DONE, nextEventAt = null)

    fun checkMissed(): WakeSession {
        check(phase == Phase.CHECKING || phase == Phase.CHECK_PENDING) { "No check running" }
        return copy(phase = Phase.RINGING, nextEventAt = null)
    }

    companion object {
        fun start(alarmId: Long, occurrence: LocalDateTime) = WakeSession(alarmId, occurrence, Phase.RINGING)
    }
}
