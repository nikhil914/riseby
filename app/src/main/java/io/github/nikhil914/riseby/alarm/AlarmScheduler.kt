package io.github.nikhil914.riseby.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.core.SleepPlanner
import io.github.nikhil914.riseby.data.Repo
import io.github.nikhil914.riseby.ui.MainActivity
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {
    const val ACTION_RING = "io.github.nikhil914.riseby.RING"
    const val ACTION_CHECK = "io.github.nikhil914.riseby.CHECK"
    const val ACTION_CHECK_TIMEOUT = "io.github.nikhil914.riseby.CHECK_TIMEOUT"
    const val ACTION_PRE_ALARM = "io.github.nikhil914.riseby.PRE_ALARM"
    const val ACTION_BEDTIME = "io.github.nikhil914.riseby.BEDTIME"
    const val ACTION_ALREADY_UP = "io.github.nikhil914.riseby.ALREADY_UP"
    const val ACTION_SNOOZE = "io.github.nikhil914.riseby.SNOOZE"
    const val ACTION_CONFIRM = "io.github.nikhil914.riseby.CONFIRM"
    const val EXTRA_ID = "alarm_id"

    private const val KIND_RING = 0
    private const val KIND_CHECK = 1
    private const val KIND_CHECK_TIMEOUT = 2
    private const val KIND_PRE_ALARM = 3
    private const val BEDTIME_CODE = Int.MAX_VALUE - 7

    private val kinds = mapOf(
        KIND_RING to ACTION_RING,
        KIND_CHECK to ACTION_CHECK,
        KIND_CHECK_TIMEOUT to ACTION_CHECK_TIMEOUT,
        KIND_PRE_ALARM to ACTION_PRE_ALARM,
    )

    fun rescheduleAll(context: Context, afterBoot: Boolean = false) {
        val repo = Repo.get(context)
        repo.alarms.value.forEach { reschedule(context, it.id, afterBoot) }
        repo.sessions.value.keys.filter { repo.alarm(it) == null }.forEach(repo::removeSession)
        scheduleBedtime(context)
    }

    fun reschedule(context: Context, id: Long, afterBoot: Boolean = false) {
        val am = context.getSystemService(AlarmManager::class.java)
        kinds.forEach { (kind, action) -> am.cancel(pending(context, id, kind, action)) }

        val repo = Repo.get(context)
        val alarm = repo.alarm(id) ?: return
        val now = LocalDateTime.now()
        val session = repo.session(id)
        if (session != null && session.isActive) {
            val at = session.nextEventAt
            when (session.phase) {
                Phase.SNOOZED -> setClock(context, id, KIND_RING, at ?: now)
                Phase.CHECK_PENDING -> setClock(context, id, KIND_CHECK, at ?: now)
                Phase.CHECKING -> setClock(context, id, KIND_CHECK_TIMEOUT, at ?: now)
                Phase.RINGING -> if (afterBoot) setClock(context, id, KIND_RING, now.plusSeconds(3))
                Phase.DONE -> Unit
            }
            return
        }

        val next = alarm.next(now) ?: return
        setClock(context, id, KIND_RING, next)
        val pre = next.minusMinutes(30)
        if (repo.settings.value.preAlarm && !alarm.isTest && pre.isAfter(now)) {
            setExact(context, millis(pre), pending(context, id, KIND_PRE_ALARM, ACTION_PRE_ALARM))
        }
    }

    fun scheduleBedtime(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = bedtimePending(context)
        am.cancel(pi)
        val repo = Repo.get(context)
        val settings = repo.settings.value
        if (!settings.bedtimeReminder) return
        val now = LocalDateTime.now()
        val reminder = repo.alarms.value
            .filter { !it.isTest }
            .mapNotNull { it.next(now) }
            .map { SleepPlanner.bedtimeReminder(it, settings.targetSleepMinutes) }
            .filter { it.isAfter(now) }
            .minOrNull() ?: return
        setExact(context, millis(reminder), pi)
    }

    private fun setClock(context: Context, id: Long, kind: Int, at: LocalDateTime) {
        val am = context.getSystemService(AlarmManager::class.java)
        val op = pending(context, id, kind, kinds.getValue(kind))
        val show = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (canExact(am)) {
            try {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(millis(at), show), op)
                return
            } catch (_: SecurityException) {
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(at), op)
    }

    private fun setExact(context: Context, at: Long, op: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        if (canExact(am)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
                return
            } catch (_: SecurityException) {
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
    }

    fun canExact(am: AlarmManager): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    private fun millis(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun pending(context: Context, id: Long, kind: Int, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode(id, kind),
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun bedtimePending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            BEDTIME_CODE,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_BEDTIME),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun requestCode(id: Long, kind: Int): Int = ((id % 10_000_000L).toInt() * 8) + kind
}
