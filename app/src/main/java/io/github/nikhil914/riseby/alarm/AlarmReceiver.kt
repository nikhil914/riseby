package io.github.nikhil914.riseby.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.nikhil914.riseby.data.Repo

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1)
        when (intent.action) {
            AlarmScheduler.ACTION_RING -> WakeController.onRing(context, id)
            AlarmScheduler.ACTION_CHECK -> WakeController.onCheck(context, id)
            AlarmScheduler.ACTION_CHECK_TIMEOUT -> WakeController.onCheckTimeout(context, id)
            AlarmScheduler.ACTION_PRE_ALARM -> WakeController.onPreAlarm(context, id)
            AlarmScheduler.ACTION_ALREADY_UP -> WakeController.alreadyUp(context, id)
            AlarmScheduler.ACTION_SNOOZE -> WakeController.snooze(context, id)
            AlarmScheduler.ACTION_CONFIRM -> WakeController.confirmAwake(context, id)
            AlarmScheduler.ACTION_BEDTIME -> WakeController.onBedtime(context)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val boot = intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED || intent.action == Intent.ACTION_BOOT_COMPLETED
        val bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        val afterBoot = boot && Repo.get(context).markBoot(bootCount)
        AlarmScheduler.rescheduleAll(context, afterBoot)
    }
}
