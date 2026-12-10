package io.github.nikhil914.riseby.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.nikhil914.riseby.alarm.AlarmScheduler
import io.github.nikhil914.riseby.alarm.WakeController
import io.github.nikhil914.riseby.core.SleepPlanner
import io.github.nikhil914.riseby.data.Alarm
import io.github.nikhil914.riseby.data.Repo
import java.time.LocalDateTime

@Composable
fun SleepScreen(modifier: Modifier) {
    val context = LocalContext.current
    val repo = remember { Repo.get(context) }
    val alarms by repo.alarms.collectAsState()
    val settings by repo.settings.collectAsState()
    val now = rememberNow(15_000)
    var bedside by remember { mutableStateOf(false) }
    var napMessage by remember { mutableStateOf<String?>(null) }

    val next = alarms.filter { !it.isTest }.mapNotNull { a -> a.next(now)?.let { a to it } }.minByOrNull { it.second }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Sleep", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(16.dp)) {
                if (next == null) {
                    Text("No alarm set.", style = MaterialTheme.typography.titleMedium)
                } else {
                    val (alarm, at) = next
                    Text("Next alarm", style = MaterialTheme.typography.labelLarge)
                    Text("${dayLabel(at.toLocalDate(), now)} ${at.hm()}", fontSize = 36.sp, fontWeight = FontWeight.Light)
                    Text("${alarm.label}, ${untilText(now, at)}", color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Sleep now and you get about ${durationText(SleepPlanner.sleepIfNow(now, at))}.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { bedside = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("Going to sleep now")
                    }
                }
            }
        }

        if (next != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Best times to fall asleep", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Full 90 minute sleep cycles plus 15 minutes to drift off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SleepPlanner.bedtimes(next.second).forEach { b ->
                        val passed = !b.at.isAfter(now)
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(
                                b.at.hm(),
                                style = MaterialTheme.typography.titleLarge,
                                color = if (passed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${durationText(java.time.Duration.ofMinutes(b.sleepMinutes.toLong()))} · ${b.cycles} cycles",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp)) {
                Text("Quick nap", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    listOf(20, 30, 90).forEach { minutes ->
                        OutlinedButton(onClick = {
                            val at = LocalDateTime.now().plusMinutes(minutes.toLong()).withSecond(0).withNano(0)
                            WakeController.save(
                                context,
                                Alarm(
                                    id = repo.newId(),
                                    time = at.toLocalTime(),
                                    date = at.toLocalDate(),
                                    label = "Nap",
                                    sourceText = "nap $minutes min",
                                    snoozeMinutes = settings.snoozeMinutes,
                                    maxSnoozes = 1,
                                    problems = settings.problems,
                                    difficulty = settings.difficulty,
                                    wakeCheck = settings.wakeCheck,
                                    wakeCheckDelayMinutes = settings.wakeCheckDelayMinutes,
                                ),
                            )
                            napMessage = "Nap alarm set for ${at.hm()}."
                        }) { Text("$minutes min") }
                    }
                }
                napMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp)) {
                SwitchRow(
                    "Bedtime reminder",
                    settings.bedtimeReminder,
                    {
                        repo.updateSettings { s -> s.copy(bedtimeReminder = it) }
                        AlarmScheduler.scheduleBedtime(context)
                    },
                    "A notification when it's time to sleep for the next alarm",
                )
                Stepper(
                    "Sleep target",
                    settings.targetSleepMinutes,
                    {
                        repo.updateSettings { s -> s.copy(targetSleepMinutes = it) }
                        AlarmScheduler.scheduleBedtime(context)
                    },
                    300..600,
                    step = 15,
                    format = { durationText(java.time.Duration.ofMinutes(it.toLong())) },
                )
            }
        }
    }

    if (bedside) {
        BedsideClock(next?.second, onClose = { bedside = false })
    }
}

@Composable
private fun BedsideClock(wake: LocalDateTime?, onClose: () -> Unit) {
    val activity = LocalContext.current as? Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    val now = rememberNow()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(now.hm(), fontSize = 96.sp, fontWeight = FontWeight.Thin, color = Color(0xFF5A3A2A))
                if (wake != null) {
                    Text(
                        "Alarm ${wake.hm()} · ${durationText(SleepPlanner.sleepIfNow(now, wake))} of sleep",
                        color = Color(0xFF4A4A4A),
                    )
                }
                Text("Tap to close", color = Color(0xFF333333), modifier = Modifier.padding(top = 24.dp))
            }
        }
    }
}
