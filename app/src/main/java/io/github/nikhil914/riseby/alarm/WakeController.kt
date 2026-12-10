package io.github.nikhil914.riseby.alarm

import android.content.Context
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.core.Schedule
import io.github.nikhil914.riseby.core.SnoozeDecision
import io.github.nikhil914.riseby.core.SnoozePolicy
import io.github.nikhil914.riseby.core.WakeSession
import io.github.nikhil914.riseby.data.Alarm
import io.github.nikhil914.riseby.data.Repo
import java.time.LocalDateTime
import java.time.LocalTime

/** Every state change of a morning goes through here so the stored session, sound and schedule stay in step. */
object WakeController {

    const val CHECK_WINDOW_SECONDS = 60L

    fun onRing(context: Context, id: Long) {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return
        val now = LocalDateTime.now()
        val existing = repo.session(id)
        val session = if (existing != null && existing.isActive && existing.occurrence.isAfter(now.minusHours(12))) {
            existing.ringAgain()
        } else {
            val occurrence = Schedule.nextTrigger(
                alarm.time, alarm.repeatDays, alarm.date, alarm.handledThrough, now.minusMinutes(10),
            )
            if (!alarm.enabled || occurrence == null || occurrence.isAfter(now.plusMinutes(1))) {
                AlarmScheduler.reschedule(context, id)
                return
            }
            WakeSession.start(id, occurrence)
        }
        repo.putSession(session)
        Notifications.cancelStatus(context, id)
        Notifications.cancelPreAlarm(context, id)
        AlarmService.start(context, id, AlarmService.MODE_RING)
    }

    fun onCheck(context: Context, id: Long) {
        val repo = Repo.get(context)
        val session = repo.session(id) ?: return
        if (session.phase != Phase.CHECK_PENDING) return
        repo.putSession(session.checkStarted(LocalDateTime.now().plusSeconds(CHECK_WINDOW_SECONDS)))
        Notifications.cancelStatus(context, id)
        AlarmScheduler.reschedule(context, id)
        AlarmService.start(context, id, AlarmService.MODE_CHECK)
    }

    fun onCheckTimeout(context: Context, id: Long) {
        val repo = Repo.get(context)
        val session = repo.session(id) ?: return
        if (session.phase != Phase.CHECKING && session.phase != Phase.CHECK_PENDING) return
        repo.putSession(session.checkMissed())
        AlarmScheduler.reschedule(context, id)
        AlarmService.start(context, id, AlarmService.MODE_RING)
    }

    fun snoozePreview(context: Context, id: Long): SnoozeDecision {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return SnoozeDecision.Denied("Alarm not found")
        val session = repo.session(id) ?: return SnoozeDecision.Denied("Not ringing")
        if (session.phase != Phase.RINGING) return SnoozeDecision.Denied("Not ringing")
        return SnoozePolicy.decide(
            snoozesUsed = session.snoozesUsed,
            maxSnoozes = alarm.maxSnoozes,
            snoozeMinutes = alarm.snoozeMinutes,
            now = LocalDateTime.now(),
            latestSafe = alarm.latestSafe(session.occurrence),
        )
    }

    fun snooze(context: Context, id: Long): SnoozeDecision {
        val decision = snoozePreview(context, id)
        if (decision is SnoozeDecision.Allowed) {
            val repo = Repo.get(context)
            val session = repo.session(id) ?: return decision
            repo.putSession(session.snooze(decision.at))
            AlarmService.stop(context)
            AlarmScheduler.reschedule(context, id)
            Notifications.status(
                context, id,
                "Snoozed until ${fmt(decision.at.toLocalTime())}",
                "${decision.remaining} snooze${if (decision.remaining == 1) "" else "s"} left",
            )
        }
        return decision
    }

    /** Challenge solved. Returns the time of the wake-up check, or null when the morning is closed. */
    fun dismissed(context: Context, id: Long): LocalDateTime? {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return null
        val session = repo.session(id) ?: return null
        if (session.phase != Phase.RINGING) return null
        val checkAt = if (alarm.wakeCheck) {
            LocalDateTime.now().plusMinutes(alarm.wakeCheckDelayMinutes.toLong()).withNano(0)
        } else {
            null
        }
        val next = session.dismissed(checkAt)
        if (next.phase == Phase.DONE) {
            finish(context, alarm, next)
            return null
        }
        repo.putSession(next)
        AlarmService.stop(context)
        AlarmScheduler.reschedule(context, id)
        Notifications.status(
            context, id,
            "Wake-up check at ${fmt(checkAt!!.toLocalTime())}",
            "Keep the phone close. You'll need one tap to prove you're up.",
        )
        return checkAt
    }

    fun confirmAwake(context: Context, id: Long) {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return
        val session = repo.session(id) ?: return
        finish(context, alarm, session.confirmedAwake())
    }

    private fun finish(context: Context, alarm: Alarm, session: WakeSession) {
        val repo = Repo.get(context)
        repo.removeSession(alarm.id)
        val handled = listOfNotNull(alarm.handledThrough, session.occurrence).max()
        if (alarm.isTest) {
            repo.delete(alarm.id)
        } else {
            repo.upsert(alarm.copy(handledThrough = handled, enabled = alarm.enabled && alarm.isRepeating))
        }
        AlarmService.stop(context)
        Notifications.cancelStatus(context, alarm.id)
        Notifications.cancelPreAlarm(context, alarm.id)
        AlarmScheduler.reschedule(context, alarm.id)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun onPreAlarm(context: Context, id: Long) {
        val alarm = Repo.get(context).alarm(id) ?: return
        val next = alarm.next(LocalDateTime.now()) ?: return
        Notifications.preAlarm(context, alarm, next)
    }

    /** Skip the upcoming occurrence because the user is already awake. */
    fun alreadyUp(context: Context, id: Long) {
        skipNext(context, id)
        Notifications.cancelPreAlarm(context, id)
    }

    fun skipNext(context: Context, id: Long) {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return
        val next = alarm.next(LocalDateTime.now()) ?: return
        repo.upsert(alarm.copy(handledThrough = next, enabled = alarm.isRepeating))
        AlarmScheduler.reschedule(context, id)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun undoSkip(context: Context, id: Long) {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return
        repo.upsert(alarm.copy(handledThrough = null))
        AlarmScheduler.reschedule(context, id)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun setEnabled(context: Context, id: Long, enabled: Boolean) {
        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return
        var updated = alarm.copy(enabled = enabled, handledThrough = null)
        if (enabled && !alarm.isRepeating) {
            val now = LocalDateTime.now()
            if (alarm.date == null || !LocalDateTime.of(alarm.date, alarm.time).isAfter(now)) {
                var date = now.toLocalDate()
                if (!LocalDateTime.of(date, alarm.time).isAfter(now)) date = date.plusDays(1)
                updated = updated.copy(date = date)
            }
        }
        repo.upsert(updated)
        if (!enabled) {
            repo.removeSession(id)
            Notifications.cancelStatus(context, id)
            Notifications.cancelPreAlarm(context, id)
        }
        AlarmScheduler.reschedule(context, id)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun save(context: Context, alarm: Alarm) {
        Repo.get(context).upsert(alarm)
        AlarmScheduler.reschedule(context, alarm.id)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun delete(context: Context, id: Long) {
        val repo = Repo.get(context)
        val ringing = repo.session(id)?.phase.let { it == Phase.RINGING || it == Phase.CHECKING }
        repo.delete(id)
        if (ringing) AlarmService.stop(context)
        Notifications.cancelStatus(context, id)
        Notifications.cancelPreAlarm(context, id)
        AlarmScheduler.reschedule(context, id)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun startTest(context: Context) {
        val repo = Repo.get(context)
        val settings = repo.settings.value
        val at = LocalDateTime.now().plusSeconds(10).withNano(0)
        val alarm = Alarm(
            id = repo.newId(),
            time = at.toLocalTime(),
            date = at.toLocalDate(),
            label = "Test alarm",
            snoozeMinutes = 1,
            maxSnoozes = 1,
            problems = 1,
            difficulty = settings.difficulty,
            wakeCheck = false,
            isTest = true,
        )
        save(context, alarm)
    }

    fun onBedtime(context: Context) {
        val repo = Repo.get(context)
        val now = LocalDateTime.now()
        val next = repo.alarms.value.filter { !it.isTest }.mapNotNull { it.next(now) }.minOrNull()
        if (next != null) Notifications.bedtime(context, next)
        AlarmScheduler.scheduleBedtime(context)
    }

    fun fmt(t: LocalTime): String = "%02d:%02d".format(t.hour, t.minute)
}
