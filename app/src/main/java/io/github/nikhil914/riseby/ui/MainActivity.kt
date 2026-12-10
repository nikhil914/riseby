package io.github.nikhil914.riseby.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import io.github.nikhil914.riseby.alarm.AlarmScheduler
import io.github.nikhil914.riseby.alarm.Notifications
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.data.Repo

class MainActivity : ComponentActivity() {

    private var resumes by mutableIntStateOf(0)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { resumes++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifications.createChannels(this)
        AlarmScheduler.rescheduleAll(this)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            RiseByTheme {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == 0, onClick = { tab = 0 },
                                icon = { Icon(Icons.Filled.Alarm, null) }, label = { Text("Alarms") },
                            )
                            NavigationBarItem(
                                selected = tab == 1, onClick = { tab = 1 },
                                icon = { Icon(Icons.Filled.Bedtime, null) }, label = { Text("Sleep") },
                            )
                            NavigationBarItem(
                                selected = tab == 2, onClick = { tab = 2 },
                                icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("Settings") },
                            )
                        }
                    },
                ) { padding ->
                    val modifier = Modifier.padding(padding)
                    when (tab) {
                        0 -> AlarmsScreen(modifier, resumes, onOpenSettings = { tab = 2 })
                        1 -> SleepScreen(modifier)
                        else -> SettingsScreen(modifier, resumes)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
        val sessions = Repo.get(this).sessions.value.values
        sessions.firstOrNull { it.phase == Phase.RINGING }?.let {
            startActivity(Intent(this, RingActivity::class.java).putExtra(AlarmScheduler.EXTRA_ID, it.alarmId))
            return
        }
        sessions.firstOrNull { it.phase == Phase.CHECKING }?.let {
            startActivity(Intent(this, CheckActivity::class.java).putExtra(AlarmScheduler.EXTRA_ID, it.alarmId))
        }
    }
}
