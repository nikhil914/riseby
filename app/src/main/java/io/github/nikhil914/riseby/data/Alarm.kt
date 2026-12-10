package io.github.nikhil914.riseby.data

import io.github.nikhil914.riseby.core.Difficulty
import io.github.nikhil914.riseby.core.Schedule
import io.github.nikhil914.riseby.core.SnoozePolicy
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class Alarm(
    val id: Long,
    val time: LocalTime,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val date: LocalDate? = null,
    val label: String = "Wake up",
    val enabled: Boolean = true,
    val sourceText: String = "",
    val deadlineOffsetMinutes: Int = 0,
    val commuteMinutes: Int = 0,
    val snoozeMinutes: Int = 5,
    val maxSnoozes: Int = 3,
    val problems: Int = 3,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val wakeCheck: Boolean = true,
    val wakeCheckDelayMinutes: Int = 3,
    val handledThrough: LocalDateTime? = null,
    val isTest: Boolean = false,
) {
    val isRepeating: Boolean get() = repeatDays.isNotEmpty()

    val deadline: LocalTime? get() = if (deadlineOffsetMinutes > 0) time.plusMinutes(deadlineOffsetMinutes.toLong()) else null

    fun next(now: LocalDateTime): LocalDateTime? =
        if (!enabled) null else Schedule.nextTrigger(time, repeatDays, date, handledThrough, now)

    fun latestSafe(occurrence: LocalDateTime): LocalDateTime? =
        SnoozePolicy.latestSafe(occurrence, deadlineOffsetMinutes, commuteMinutes)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("time", time.toString())
        put("days", JSONArray(repeatDays.map { it.value }))
        date?.let { put("date", it.toString()) }
        put("label", label)
        put("enabled", enabled)
        put("source", sourceText)
        put("deadlineOffset", deadlineOffsetMinutes)
        put("commute", commuteMinutes)
        put("snoozeMinutes", snoozeMinutes)
        put("maxSnoozes", maxSnoozes)
        put("problems", problems)
        put("difficulty", difficulty.name)
        put("wakeCheck", wakeCheck)
        put("wakeCheckDelay", wakeCheckDelayMinutes)
        handledThrough?.let { put("handledThrough", it.toString()) }
        put("test", isTest)
    }

    companion object {
        fun fromJson(o: JSONObject): Alarm {
            val days = o.optJSONArray("days")
            return Alarm(
                id = o.getLong("id"),
                time = LocalTime.parse(o.getString("time")),
                repeatDays = buildSet {
                    if (days != null) for (i in 0 until days.length()) add(DayOfWeek.of(days.getInt(i)))
                },
                date = o.optString("date").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                label = o.optString("label", "Wake up"),
                enabled = o.optBoolean("enabled", true),
                sourceText = o.optString("source"),
                deadlineOffsetMinutes = o.optInt("deadlineOffset"),
                commuteMinutes = o.optInt("commute"),
                snoozeMinutes = o.optInt("snoozeMinutes", 5),
                maxSnoozes = o.optInt("maxSnoozes", 3),
                problems = o.optInt("problems", 3),
                difficulty = runCatching { Difficulty.valueOf(o.optString("difficulty")) }.getOrDefault(Difficulty.MEDIUM),
                wakeCheck = o.optBoolean("wakeCheck", true),
                wakeCheckDelayMinutes = o.optInt("wakeCheckDelay", 3),
                handledThrough = o.optString("handledThrough").takeIf { it.isNotEmpty() }?.let(LocalDateTime::parse),
                isTest = o.optBoolean("test", false),
            )
        }
    }
}

data class Settings(
    val commuteMinutes: Int = 30,
    val prepMinutes: Int = 45,
    val snoozeMinutes: Int = 5,
    val maxSnoozes: Int = 3,
    val problems: Int = 3,
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val wakeCheck: Boolean = true,
    val wakeCheckDelayMinutes: Int = 3,
    val soundUri: String? = null,
    val vibrate: Boolean = true,
    val preAlarm: Boolean = true,
    val bedtimeReminder: Boolean = false,
    val targetSleepMinutes: Int = 450,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("commute", commuteMinutes)
        put("prep", prepMinutes)
        put("snoozeMinutes", snoozeMinutes)
        put("maxSnoozes", maxSnoozes)
        put("problems", problems)
        put("difficulty", difficulty.name)
        put("wakeCheck", wakeCheck)
        put("wakeCheckDelay", wakeCheckDelayMinutes)
        soundUri?.let { put("sound", it) }
        put("vibrate", vibrate)
        put("preAlarm", preAlarm)
        put("bedtimeReminder", bedtimeReminder)
        put("targetSleep", targetSleepMinutes)
    }

    companion object {
        fun fromJson(o: JSONObject) = Settings(
            commuteMinutes = o.optInt("commute", 30),
            prepMinutes = o.optInt("prep", 45),
            snoozeMinutes = o.optInt("snoozeMinutes", 5),
            maxSnoozes = o.optInt("maxSnoozes", 3),
            problems = o.optInt("problems", 3),
            difficulty = runCatching { Difficulty.valueOf(o.optString("difficulty")) }.getOrDefault(Difficulty.MEDIUM),
            wakeCheck = o.optBoolean("wakeCheck", true),
            wakeCheckDelayMinutes = o.optInt("wakeCheckDelay", 3),
            soundUri = o.optString("sound").takeIf { it.isNotEmpty() },
            vibrate = o.optBoolean("vibrate", true),
            preAlarm = o.optBoolean("preAlarm", true),
            bedtimeReminder = o.optBoolean("bedtimeReminder", false),
            targetSleepMinutes = o.optInt("targetSleep", 450),
        )
    }
}
