package io.github.nikhil914.riseby.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import io.github.nikhil914.riseby.alarm.AlarmScheduler
import io.github.nikhil914.riseby.alarm.WakeController
import io.github.nikhil914.riseby.core.Difficulty
import io.github.nikhil914.riseby.data.Repo

const val PRIVACY_URL = "https://nikhil914.github.io/riseby/privacy/"

@Composable
fun SettingsScreen(modifier: Modifier, resumes: Int) {
    val context = LocalContext.current
    val repo = remember { Repo.get(context) }
    val settings by repo.settings.collectAsState()
    val health = remember(resumes) { healthItems(context) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            repo.updateSettings { it.copy(soundUri = uri?.toString()) }
        }
    }
    val soundName = remember(settings.soundUri) {
        val uri = settings.soundUri?.let(Uri::parse) ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
        runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull() ?: "Default alarm"
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Section("Can the alarm ring?") {
            health.forEach { item ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (item.ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = when {
                            item.ok -> MaterialTheme.colorScheme.secondary
                            item.required -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        if (!item.ok) Text(item.detail, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!item.ok && item.fix != null) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(item.fix.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text("Fix") }
                    }
                }
            }
            Text(
                "Alarms always ring at full alarm volume, even if the phone is on silent.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    WakeController.startTest(context)
                    testMessage = "Test alarm rings in 10 seconds. Lock the phone to see the full-screen alarm."
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text("Test alarm in 10 seconds") }
            testMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }

        Section("Office deadline") {
            Stepper("Commute", settings.commuteMinutes, { v -> repo.updateSettings { it.copy(commuteMinutes = v) } }, 0..180, 5, { "$it min" })
            Stepper("Getting ready", settings.prepMinutes, { v -> repo.updateSettings { it.copy(prepMinutes = v) } }, 0..180, 5, { "$it min" })
            Text(
                "\"office by 9:30\" rings this much earlier. Override per alarm: \"office 9:30 commute 40m ready 20m\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section("New alarm defaults") {
            Stepper("Snooze length", settings.snoozeMinutes, { v -> repo.updateSettings { it.copy(snoozeMinutes = v) } }, 1..30, format = { "$it min" })
            Stepper("Snoozes allowed", settings.maxSnoozes, { v -> repo.updateSettings { it.copy(maxSnoozes = v) } }, 0..10)
            Stepper("Problems to solve", settings.problems, { v -> repo.updateSettings { it.copy(problems = v) } }, 1..10)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { d ->
                    FilterChip(
                        selected = settings.difficulty == d,
                        onClick = { repo.updateSettings { it.copy(difficulty = d) } },
                        label = { Text(d.name.lowercase().replaceFirstChar(Char::uppercase)) },
                    )
                }
            }
            SwitchRow(
                "Wake-up check", settings.wakeCheck, { v -> repo.updateSettings { it.copy(wakeCheck = v) } },
                "After you turn the alarm off, one tap is needed a few minutes later or it rings again",
            )
            if (settings.wakeCheck) {
                Stepper("Check after", settings.wakeCheckDelayMinutes, { v -> repo.updateSettings { it.copy(wakeCheckDelayMinutes = v) } }, 1..15, format = { "$it min" })
            }
        }

        Section("Sound") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(soundName, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, settings.soundUri?.let(Uri::parse))
                    runCatching { picker.launch(intent) }
                }) { Text("Change") }
            }
            SwitchRow("Vibrate", settings.vibrate, { v -> repo.updateSettings { it.copy(vibrate = v) } })
            SwitchRow(
                "\"Already up?\" reminder", settings.preAlarm,
                { v ->
                    repo.updateSettings { it.copy(preAlarm = v) }
                    AlarmScheduler.rescheduleAll(context)
                },
                "30 minutes before an alarm, lets you turn it off if you're already awake",
            )
        }

        TextButton(onClick = { uriHandler.openUri(PRIVACY_URL) }) { Text("Privacy policy") }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
            content()
        }
    }
}
