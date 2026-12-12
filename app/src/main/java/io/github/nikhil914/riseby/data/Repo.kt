package io.github.nikhil914.riseby.data

import android.content.Context
import android.content.SharedPreferences
import io.github.nikhil914.riseby.core.Phase
import io.github.nikhil914.riseby.core.WakeSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

/** Single source of truth for alarms, wake sessions and settings, stored in SharedPreferences. */
class Repo private constructor(context: Context) {

    private val prefs: SharedPreferences = openPrefs(context)

    private val _alarms = MutableStateFlow(loadAlarms())
    val alarms: StateFlow<List<Alarm>> = _alarms

    private val _sessions = MutableStateFlow(loadSessions())
    val sessions: StateFlow<Map<Long, WakeSession>> = _sessions

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<Settings> = _settings

    fun alarm(id: Long): Alarm? = _alarms.value.firstOrNull { it.id == id }

    fun session(id: Long): WakeSession? = _sessions.value[id]

    @Synchronized
    fun upsert(alarm: Alarm) {
        val list = _alarms.value.filterNot { it.id == alarm.id } + alarm
        saveAlarms(list.sortedBy { it.time })
    }

    @Synchronized
    fun delete(id: Long) {
        saveAlarms(_alarms.value.filterNot { it.id == id })
        removeSession(id)
    }

    @Synchronized
    fun newId(): Long {
        val next = prefs.getLong("nextId", 1)
        prefs.edit().putLong("nextId", next + 1).apply()
        return next
    }

    @Synchronized
    fun putSession(session: WakeSession) {
        saveSessions(_sessions.value + (session.alarmId to session))
    }

    @Synchronized
    fun removeSession(id: Long) {
        if (id in _sessions.value) saveSessions(_sessions.value - id)
    }

    @Synchronized
    fun updateSettings(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        prefs.edit().putString("settings", s.toJson().toString()).apply()
        _settings.value = s
    }

    /** True the first time it sees this boot; both boot broadcasts arrive on every boot. */
    @Synchronized
    fun markBoot(bootCount: Int): Boolean {
        if (bootCount < 0) return true
        if (prefs.getInt("bootCount", -1) == bootCount) return false
        prefs.edit().putInt("bootCount", bootCount).commit()
        return true
    }

    var savedAlarmVolume: Int
        get() = prefs.getInt("savedVolume", -1)
        set(value) = prefs.edit().putInt("savedVolume", value).apply()

    private fun saveAlarms(list: List<Alarm>) {
        prefs.edit().putString("alarms", JSONArray(list.map { it.toJson() }).toString()).commit()
        _alarms.value = list
    }

    private fun saveSessions(map: Map<Long, WakeSession>) {
        val arr = JSONArray()
        map.values.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.alarmId)
                    put("occurrence", s.occurrence.toString())
                    put("phase", s.phase.name)
                    put("snoozes", s.snoozesUsed)
                    s.nextEventAt?.let { put("next", it.toString()) }
                },
            )
        }
        prefs.edit().putString("sessions", arr.toString()).commit()
        _sessions.value = map
    }

    private fun loadAlarms(): List<Alarm> = runCatching {
        val arr = JSONArray(prefs.getString("alarms", "[]"))
        (0 until arr.length()).map { Alarm.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun loadSessions(): Map<Long, WakeSession> = runCatching {
        val arr = JSONArray(prefs.getString("sessions", "[]"))
        (0 until arr.length()).associate {
            val o = arr.getJSONObject(it)
            val s = WakeSession(
                alarmId = o.getLong("id"),
                occurrence = LocalDateTime.parse(o.getString("occurrence")),
                phase = Phase.valueOf(o.getString("phase")),
                snoozesUsed = o.optInt("snoozes"),
                nextEventAt = o.optString("next").takeIf { n -> n.isNotEmpty() }?.let(LocalDateTime::parse),
            )
            s.alarmId to s
        }
    }.getOrDefault(emptyMap())

    private fun loadSettings(): Settings = runCatching {
        Settings.fromJson(JSONObject(prefs.getString("settings", "{}")!!))
    }.getOrDefault(Settings())

    companion object {
        private const val NAME = "riseby"

        @Volatile private var instance: Repo? = null

        // Alarms have to ring after a reboot before the first unlock, so the data lives in
        // device-protected storage. Older installs keep it in credential storage; move it once.
        private fun openPrefs(context: Context): SharedPreferences {
            val storage = context.createDeviceProtectedStorageContext()
            if (storage.getSharedPreferences(NAME, Context.MODE_PRIVATE).all.isEmpty()) {
                storage.moveSharedPreferencesFrom(context, NAME)
            }
            return storage.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        }

        fun get(context: Context): Repo = instance ?: synchronized(this) {
            instance ?: Repo(context.applicationContext).also { instance = it }
        }
    }
}
