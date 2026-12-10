package io.github.nikhil914.riseby.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nikhil914.riseby.alarm.WakeController
import io.github.nikhil914.riseby.core.DeadlineParser
import io.github.nikhil914.riseby.core.Difficulty
import io.github.nikhil914.riseby.core.ParseDefaults
import io.github.nikhil914.riseby.core.ParseResult
import io.github.nikhil914.riseby.core.ParsedAlarm
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.core.Schedule
import io.github.nikhil914.riseby.core.WakeSession
import io.github.nikhil914.riseby.data.Alarm
import io.github.nikhil914.riseby.data.Repo
import io.github.nikhil914.riseby.data.Settings
import java.time.LocalDateTime

@Composable
fun AlarmsScreen(modifier: Modifier, resumes: Int, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repo.get(context) }
    val alarms by repo.alarms.collectAsState()
    val sessions by repo.sessions.collectAsState()
    val settings by repo.settings.collectAsState()
    val now = rememberNow(15_000)
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Alarm?>(null) }
    val problems = remember(resumes) { healthItems(context).filter { !it.ok && it.required } }

    val result = remember(text, settings, now) {
        if (text.isBlank()) null else DeadlineParser.parse(text, now, ParseDefaults(settings.commuteMinutes, settings.prepMinutes))
    }

    fun create() {
        val parsed = (result as? ParseResult.Ok)?.alarm ?: return
        WakeController.save(context, newAlarm(repo.newId(), parsed, text.trim(), settings))
        text = ""
        focus.clearFocus()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("RiseBy", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Tell me when you need to be up, or when you need to be at the office.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("When?") },
                        placeholder = { Text("office by 9:30 weekdays") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { create() }),
                    )
                    Spacer(Modifier.height(8.dp))
                    when (val r = result) {
                        null -> Text(
                            "Examples: \"7:15\", \"office 9:30 commute 40m\", \"in 8 hours\", \"tomorrow 6am\", \"mon wed fri 6:30\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        is ParseResult.Error -> Text(r.message, color = MaterialTheme.colorScheme.error)
                        is ParseResult.Ok -> {
                            val next = Schedule.nextTrigger(r.alarm.wakeTime, r.alarm.repeatDays, r.alarm.date, null, now)
                            if (next != null) {
                                Text(
                                    "Rings ${dayLabel(next.toLocalDate(), now)} ${next.hm()}, ${untilText(now, next)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(r.alarm.explanation, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { create() }, enabled = result is ParseResult.Ok, modifier = Modifier.fillMaxWidth()) {
                        Text("Set alarm")
                    }
                }
            }
        }
        if (problems.isNotEmpty()) {
            item {
                Card(
                    onClick = onOpenSettings,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null)
                        Spacer(Modifier.padding(6.dp))
                        Text("Alarms may not ring reliably: ${problems.joinToString { it.title.lowercase() }}. Tap to fix.")
                    }
                }
            }
        }
        val visible = alarms.filterNot { it.isTest }
        if (visible.isEmpty()) {
            item {
                Text(
                    "No alarms yet.",
                    modifier = Modifier.padding(top = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(visible, key = { it.id }) { alarm ->
            AlarmCard(alarm, sessions[alarm.id], now, onEdit = { editing = alarm })
        }
    }

    editing?.let { alarm -> EditAlarmDialog(alarm, settings, onDismiss = { editing = null }) }
}

fun newAlarm(id: Long, parsed: ParsedAlarm, source: String, settings: Settings) = Alarm(
    id = id,
    time = parsed.wakeTime,
    repeatDays = parsed.repeatDays,
    date = parsed.date,
    label = parsed.label,
    sourceText = source,
    deadlineOffsetMinutes = parsed.deadlineOffsetMinutes,
    commuteMinutes = parsed.commuteMinutes,
    snoozeMinutes = settings.snoozeMinutes,
    maxSnoozes = settings.maxSnoozes,
    problems = settings.problems,
    difficulty = settings.difficulty,
    wakeCheck = settings.wakeCheck,
    wakeCheckDelayMinutes = settings.wakeCheckDelayMinutes,
)

@Composable
private fun AlarmCard(alarm: Alarm, session: WakeSession?, now: LocalDateTime, onEdit: () -> Unit) {
    val context = LocalContext.current
    val next = alarm.next(now)
    val skipped = alarm.enabled && alarm.handledThrough?.isAfter(now) == true
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "%02d:%02d".format(alarm.time.hour, alarm.time.minute),
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Light,
                        color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    )
                    val deadline = alarm.deadline
                    Text(
                        alarm.label + if (deadline != null) " at %02d:%02d".format(deadline.hour, deadline.minute) else "",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Switch(checked = alarm.enabled, onCheckedChange = { WakeController.setEnabled(context, alarm.id, it) })
            }
            val schedule = when {
                alarm.isRepeating -> DeadlineParser.describeDays(alarm.repeatDays).replaceFirstChar(Char::uppercase)
                alarm.date != null -> "Once, ${dayLabel(alarm.date, now)}"
                else -> "Once"
            }
            Text(schedule, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val status = when {
                session?.phase == Phase.RINGING -> "Ringing now"
                session?.phase == Phase.SNOOZED -> "Snoozed until ${session?.nextEventAt?.hm()} (${session?.snoozesUsed} used)"
                session?.phase == Phase.CHECK_PENDING -> "Wake-up check at ${session?.nextEventAt?.hm()}"
                session?.phase == Phase.CHECKING -> "Wake-up check on screen"
                !alarm.enabled -> "Off"
                next == null -> "Not scheduled"
                else -> "Next: ${dayLabel(next.toLocalDate(), now)} ${next.hm()}, ${untilText(now, next)}" +
                    if (skipped) " (one skipped)" else ""
            }
            Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (alarm.enabled && alarm.isRepeating) {
                    if (skipped) {
                        TextButton(onClick = { WakeController.undoSkip(context, alarm.id) }) { Text("Undo skip") }
                    } else {
                        TextButton(onClick = { WakeController.skipNext(context, alarm.id) }) { Text("Skip next") }
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit") }
                IconButton(onClick = { WakeController.delete(context, alarm.id) }) { Icon(Icons.Filled.Delete, "Delete") }
            }
        }
    }
}

@Composable
private fun EditAlarmDialog(alarm: Alarm, settings: Settings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var whenText by remember { mutableStateOf(alarm.sourceText) }
    var label by remember { mutableStateOf(alarm.label) }
    var snooze by remember { mutableStateOf(alarm.snoozeMinutes) }
    var maxSnoozes by remember { mutableStateOf(alarm.maxSnoozes) }
    var problems by remember { mutableStateOf(alarm.problems) }
    var difficulty by remember { mutableStateOf(alarm.difficulty) }
    var wakeCheck by remember { mutableStateOf(alarm.wakeCheck) }
    var checkDelay by remember { mutableStateOf(alarm.wakeCheckDelayMinutes) }

    val now = LocalDateTime.now()
    val reparsed = if (whenText.isNotBlank() && whenText != alarm.sourceText) {
        DeadlineParser.parse(whenText, now, ParseDefaults(settings.commuteMinutes, settings.prepMinutes))
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit alarm") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = whenText, onValueChange = { whenText = it },
                    label = { Text("When") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                when (reparsed) {
                    is ParseResult.Error -> Text(reparsed.message, color = MaterialTheme.colorScheme.error)
                    is ParseResult.Ok -> Text(reparsed.alarm.explanation, style = MaterialTheme.typography.bodySmall)
                    null -> Unit
                }
                OutlinedTextField(
                    value = label, onValueChange = { label = it },
                    label = { Text("Label") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Stepper("Snooze length", snooze, { snooze = it }, 1..30, format = { "$it min" })
                Stepper("Snoozes allowed", maxSnoozes, { maxSnoozes = it }, 0..10)
                Stepper("Problems to solve", problems, { problems = it }, 1..10)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { d ->
                        FilterChip(
                            selected = difficulty == d, onClick = { difficulty = d },
                            label = { Text(d.name.lowercase().replaceFirstChar(Char::uppercase)) },
                        )
                    }
                }
                SwitchRow("Wake-up check", wakeCheck, { wakeCheck = it }, "Asks for one tap a few minutes later")
                if (wakeCheck) Stepper("Check after", checkDelay, { checkDelay = it }, 1..15, format = { "$it min" })
            }
        },
        confirmButton = {
            TextButton(
                enabled = reparsed !is ParseResult.Error,
                onClick = {
                    var updated = alarm.copy(
                        label = label.ifBlank { alarm.label },
                        snoozeMinutes = snooze,
                        maxSnoozes = maxSnoozes,
                        problems = problems,
                        difficulty = difficulty,
                        wakeCheck = wakeCheck,
                        wakeCheckDelayMinutes = checkDelay,
                    )
                    if (reparsed is ParseResult.Ok) {
                        val p = reparsed.alarm
                        updated = updated.copy(
                            time = p.wakeTime,
                            repeatDays = p.repeatDays,
                            date = p.date,
                            sourceText = whenText.trim(),
                            deadlineOffsetMinutes = p.deadlineOffsetMinutes,
                            commuteMinutes = p.commuteMinutes,
                            label = if (label == alarm.label) p.label else label,
                            enabled = true,
                            handledThrough = null,
                        )
                    }
                    WakeController.save(context, updated)
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
