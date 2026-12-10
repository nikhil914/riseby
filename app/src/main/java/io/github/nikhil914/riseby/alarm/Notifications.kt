package io.github.nikhil914.riseby.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.nikhil914.riseby.R
import io.github.nikhil914.riseby.data.Alarm
import io.github.nikhil914.riseby.ui.CheckActivity
import io.github.nikhil914.riseby.ui.MainActivity
import io.github.nikhil914.riseby.ui.RingActivity
import java.time.LocalDateTime

object Notifications {
    const val CHANNEL_ALARM = "alarm"
    const val CHANNEL_STATUS = "status"
    const val CHANNEL_REMINDER = "reminder"

    const val ID_RINGING = 1
    private const val ID_BEDTIME = 2

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_ALARM, "Ringing alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shown while an alarm or wake-up check is ringing"
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CHANNEL_STATUS, "Snooze and wake-up check", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows when the next snooze or wake-up check will ring"
                },
                NotificationChannel(CHANNEL_REMINDER, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Upcoming alarm and bedtime reminders"
                },
            ),
        )
    }

    fun ringing(context: Context, alarm: Alarm?, mode: Int): Notification {
        createChannels(context)
        val id = alarm?.id ?: -1L
        val check = mode == AlarmService.MODE_CHECK
        val screen = activityIntent(context, id, check)
        val builder = NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(if (check) "Are you awake?" else alarm?.label ?: "Alarm")
            .setContentText(if (check) "Tap to confirm, or the alarm rings again" else "Solve the problems to turn it off")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
        if (check) {
            builder.addAction(0, "I'm awake", broadcast(context, id, AlarmScheduler.ACTION_CONFIRM, 6))
        } else {
            builder.addAction(0, "Snooze", broadcast(context, id, AlarmScheduler.ACTION_SNOOZE, 5))
            builder.addAction(0, "I'm up", screen)
        }
        return builder.build()
    }

    fun status(context: Context, id: Long, title: String, text: String) {
        notify(
            context,
            statusId(id),
            NotificationCompat.Builder(context, CHANNEL_STATUS)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(mainIntent(context))
                .build(),
        )
    }

    fun preAlarm(context: Context, alarm: Alarm, at: LocalDateTime) {
        notify(
            context,
            preId(alarm.id),
            NotificationCompat.Builder(context, CHANNEL_REMINDER)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle("${alarm.label} alarm at ${WakeController.fmt(at.toLocalTime())}")
                .setContentText("Already awake? Turn this one off so it doesn't ring.")
                .setContentIntent(mainIntent(context))
                .setAutoCancel(true)
                .addAction(0, "I'm already up", broadcast(context, alarm.id, AlarmScheduler.ACTION_ALREADY_UP, 7))
                .build(),
        )
    }

    fun bedtime(context: Context, wake: LocalDateTime) {
        notify(
            context,
            ID_BEDTIME,
            NotificationCompat.Builder(context, CHANNEL_REMINDER)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle("Time to wind down")
                .setContentText("Your alarm rings at ${WakeController.fmt(wake.toLocalTime())}.")
                .setContentIntent(mainIntent(context))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun cancelStatus(context: Context, id: Long) = NotificationManagerCompat.from(context).cancel(statusId(id))

    fun cancelPreAlarm(context: Context, id: Long) = NotificationManagerCompat.from(context).cancel(preId(id))

    private fun statusId(id: Long) = 1_000 + (id % 100_000).toInt()

    private fun preId(id: Long) = 200_000 + (id % 100_000).toInt()

    private fun notify(context: Context, id: Int, notification: Notification) {
        createChannels(context)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (android.os.Build.VERSION.SDK_INT >= 33 && !granted) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun activityIntent(context: Context, id: Long, check: Boolean): PendingIntent {
        val cls = if (check) CheckActivity::class.java else RingActivity::class.java
        val intent = Intent(context, cls)
            .putExtra(AlarmScheduler.EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        return PendingIntent.getActivity(
            context,
            if (check) 2 else 1,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun mainIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun broadcast(context: Context, id: Long, action: String, salt: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            1_000_000 + AlarmScheduler.requestCode(id, salt % 8) + salt * 13,
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
