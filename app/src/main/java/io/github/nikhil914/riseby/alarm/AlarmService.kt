package io.github.nikhil914.riseby.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.nikhil914.riseby.data.Repo

/**
 * Plays the alarm. Forces the alarm stream to maximum while running and keeps it there,
 * then puts the user's volume back when stopped.
 */
class AlarmService : Service() {

    companion object {
        const val MODE_RING = 0
        const val MODE_CHECK = 1
        private const val EXTRA_MODE = "mode"

        fun start(context: Context, id: Long, mode: Int) {
            val intent = Intent(context, AlarmService::class.java)
                .putExtra(AlarmScheduler.EXTRA_ID, id)
                .putExtra(EXTRA_MODE, mode)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var focus: AudioFocusRequest? = null
    private var mode = MODE_RING
    private var beepCount = 0

    private val alarmAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val watchdog = object : Runnable {
        override fun run() {
            forceMaxVolume()
            player?.let { if (!it.isPlaying) runCatching { it.start() } }
            if (mode == MODE_CHECK) {
                if (beepCount++ % 3 == 0) tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            } else if (player == null) {
                tone?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900)
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(AlarmScheduler.EXTRA_ID, -1L) ?: -1L
        mode = intent?.getIntExtra(EXTRA_MODE, MODE_RING) ?: MODE_RING
        val repo = Repo.get(this)
        val alarm = repo.alarm(id)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, Notifications.ID_RINGING, Notifications.ringing(this, alarm, mode), type)

        if (alarm == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        stopSound()
        acquireWakeLock()
        if (repo.savedAlarmVolume < 0) repo.savedAlarmVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        forceMaxVolume()
        requestFocus()
        tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME) }.getOrNull()
        if (mode == MODE_RING) startPlayer(repo.settings.value.soundUri)
        if (repo.settings.value.vibrate) vibrate(mode == MODE_RING)
        beepCount = 0
        handler.removeCallbacks(watchdog)
        handler.post(watchdog)

        // Works when the app is in front; otherwise the full-screen notification opens the screen.
        runCatching { Notifications.activityIntent(this, id, mode == MODE_CHECK).send() }
        return START_REDELIVER_INTENT
    }

    private fun startPlayer(custom: String?) {
        val candidates = listOfNotNull(
            custom?.let(Uri::parse),
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        for (uri in candidates) {
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(alarmAttributes)
                mp.setDataSource(this, uri)
                mp.isLooping = true
                mp.setVolume(1f, 1f)
                mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                mp.prepare()
                mp.start()
                player = mp
                return
            } catch (_: Exception) {
                mp.release()
            }
        }
    }

    private fun forceMaxVolume() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0) }
        }
    }

    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAttributes)
            .build()
        focus = request
        runCatching { audio.requestAudioFocus(request) }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(continuous: Boolean) {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        }
        vibrator = v
        val effect = if (continuous) {
            VibrationEffect.createWaveform(longArrayOf(0, 900, 500), 0)
        } else {
            VibrationEffect.createWaveform(longArrayOf(0, 300, 2700), 0)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            v.vibrate(effect, alarmAttributes)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "riseby:ringing")
            .apply { acquire(3 * 60 * 60 * 1000L) }
    }

    private fun stopSound() {
        handler.removeCallbacks(watchdog)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        tone?.release()
        tone = null
        vibrator?.cancel()
        vibrator = null
    }

    override fun onDestroy() {
        stopSound()
        focus?.let { audio.abandonAudioFocusRequest(it) }
        val repo = Repo.get(this)
        val saved = repo.savedAlarmVolume
        if (saved >= 0) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0) }
            repo.savedAlarmVolume = -1
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
