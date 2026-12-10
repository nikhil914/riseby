package io.github.nikhil914.riseby.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nikhil914.riseby.alarm.AlarmScheduler
import io.github.nikhil914.riseby.alarm.WakeController
import io.github.nikhil914.riseby.core.ChallengeGenerator
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.core.SnoozeDecision
import io.github.nikhil914.riseby.data.Repo
import kotlinx.coroutines.delay

/** Shared setup for screens that must appear over the lock screen and can't be backed out of. */
abstract class LockScreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    protected val alarmId: Long get() = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
}

class RingActivity : LockScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = alarmId
        setContent { RiseByTheme { RingScreen(id, onFinish = { finish() }) } }
    }
}

private enum class Stage { RINGING, SOLVING, DONE }

@Composable
private fun RingScreen(id: Long, onFinish: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repo.get(context) }
    val alarms by repo.alarms.collectAsState()
    val sessions by repo.sessions.collectAsState()
    val alarm = alarms.firstOrNull { it.id == id }
    val session = sessions[id]
    val now = rememberNow()
    var stage by remember { mutableStateOf(Stage.RINGING) }
    var doneText by remember { mutableStateOf("") }

    LaunchedEffect(session?.phase, stage) {
        if (stage != Stage.DONE && session?.phase != Phase.RINGING) onFinish()
    }
    LaunchedEffect(stage) {
        if (stage == Stage.DONE) {
            delay(3000)
            onFinish()
        }
    }
    if (alarm == null) return

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Text(now.hm(), fontSize = 88.sp, fontWeight = FontWeight.Light)
            Text(alarm.label, style = MaterialTheme.typography.headlineSmall)
            val deadline = alarm.deadline
            if (deadline != null && session != null) {
                val leaveAt = session.occurrence.plusMinutes((alarm.deadlineOffsetMinutes - alarm.commuteMinutes).toLong())
                Text(
                    if (alarm.commuteMinutes > 0) {
                        "Leave by ${leaveAt.hm()} to make it for ${WakeController.fmt(deadline)}"
                    } else {
                        "Out the door at ${WakeController.fmt(deadline)}"
                    },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.weight(1f))
            when (stage) {
                Stage.RINGING -> {
                    val decision = remember(now.second / 5, session?.snoozesUsed) { WakeController.snoozePreview(context, id) }
                    Button(
                        onClick = { stage = Stage.SOLVING },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                    ) { Text("I'm up", fontSize = 22.sp) }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            if (WakeController.snooze(context, id) is SnoozeDecision.Allowed) onFinish()
                        },
                        enabled = decision is SnoozeDecision.Allowed,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Text(
                            when (decision) {
                                is SnoozeDecision.Allowed ->
                                    "Snooze ${alarm.snoozeMinutes} min (${decision.remaining} left after this)"
                                is SnoozeDecision.Denied -> decision.reason
                            },
                        )
                    }
                }
                Stage.SOLVING -> Challenge(
                    total = alarm.problems,
                    difficulty = alarm.difficulty,
                    onSolved = {
                        val checkAt = WakeController.dismissed(context, id)
                        doneText = if (checkAt != null) {
                            "Good morning. Wake-up check at ${checkAt.hm()}, keep the phone close."
                        } else {
                            "Good morning. No more alarms this morning."
                        }
                        stage = Stage.DONE
                    },
                    onBack = { stage = Stage.RINGING },
                )
                Stage.DONE -> Text(doneText, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Challenge(
    total: Int,
    difficulty: io.github.nikhil914.riseby.core.Difficulty,
    onSolved: () -> Unit,
    onBack: () -> Unit,
) {
    val generator = remember { ChallengeGenerator() }
    var problem by remember { mutableStateOf(generator.next(difficulty)) }
    var solved by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    fun submit() {
        if (input.toIntOrNull() == problem.answer) {
            solved++
            wrong = false
            if (solved >= total) {
                onSolved()
                return
            }
        } else {
            wrong = true
        }
        problem = generator.next(difficulty)
        input = ""
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text("Problem ${solved + 1} of $total", style = MaterialTheme.typography.labelLarge)
        Text("${problem.text} = ?", fontSize = 40.sp, fontWeight = FontWeight.Medium)
        Text(
            input.ifEmpty { " " },
            fontSize = 36.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        if (wrong) Text("Not quite. Try this one.", color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(8.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                row.forEach { key ->
                    val colors = if (key == "OK") ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
                    FilledTonalButton(
                        onClick = {
                            when (key) {
                                "⌫" -> input = input.dropLast(1)
                                "OK" -> submit()
                                else -> if (input.length < 5) input += key
                            }
                        },
                        colors = colors,
                        modifier = Modifier.weight(1f).aspectRatio(1.8f),
                    ) { Text(key, fontSize = 24.sp) }
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.padding(top = 4.dp)) { Text("Back") }
    }
}
