package io.github.nikhil914.riseby.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import io.github.nikhil914.riseby.alarm.WakeController
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.data.Repo
import kotlinx.coroutines.delay
import java.time.Duration

class CheckActivity : LockScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = alarmId
        setContent { RiseByTheme { CheckScreen(id, onFinish = { finish() }) } }
    }
}

@Composable
private fun CheckScreen(id: Long, onFinish: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repo.get(context) }
    val sessions by repo.sessions.collectAsState()
    val session = sessions[id]
    val now = rememberNow(500)
    var confirmed by remember { mutableStateOf(false) }

    LaunchedEffect(session?.phase, confirmed) {
        if (confirmed) {
            delay(2500)
            onFinish()
        } else if (session?.phase != Phase.CHECKING) {
            onFinish()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            if (confirmed) {
                Text(
                    "You're up. No more alarms this morning.",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text("Are you awake?", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                val left = session?.nextEventAt?.let { Duration.between(now, it).seconds.coerceAtLeast(0) } ?: 0
                Text("$left", fontSize = 96.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.primary)
                Text(
                    "seconds before the alarm rings again",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = {
                        WakeController.confirmAwake(context, id)
                        confirmed = true
                    },
                    modifier = Modifier.fillMaxWidth().height(96.dp),
                ) { Text("I'm awake", fontSize = 26.sp) }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}
