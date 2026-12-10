package io.github.nikhil914.riseby.ui

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import io.github.nikhil914.riseby.alarm.AlarmScheduler

data class HealthItem(
    val title: String,
    val ok: Boolean,
    val detail: String,
    val required: Boolean,
    val fix: Intent?,
)

fun healthItems(context: Context): List<HealthItem> {
    val pkg = Uri.parse("package:${context.packageName}")
    val items = mutableListOf<HealthItem>()

    items += HealthItem(
        title = "Notifications",
        ok = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        detail = "Needed to show the alarm screen and snooze status.",
        required = true,
        fix = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val am = context.getSystemService(AlarmManager::class.java)
        items += HealthItem(
            title = "Exact alarms",
            ok = AlarmScheduler.canExact(am),
            detail = "Lets the alarm ring on the exact minute.",
            required = true,
            fix = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg),
        )
    }

    if (Build.VERSION.SDK_INT >= 34) {
        val nm = context.getSystemService(NotificationManager::class.java)
        items += HealthItem(
            title = "Full-screen alarms",
            ok = nm.canUseFullScreenIntent(),
            detail = "Shows the alarm over the lock screen.",
            required = true,
            fix = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg),
        )
    }

    val pm = context.getSystemService(PowerManager::class.java)
    items += HealthItem(
        title = "Battery optimisation off",
        ok = pm.isIgnoringBatteryOptimizations(context.packageName),
        detail = "Recommended on phones that kill background apps (Xiaomi, Oppo, Vivo, OnePlus, Samsung). " +
            "Find RiseBy in the list and choose \"Don't optimise\" or \"Unrestricted\".",
        required = false,
        fix = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )
    return items
}
