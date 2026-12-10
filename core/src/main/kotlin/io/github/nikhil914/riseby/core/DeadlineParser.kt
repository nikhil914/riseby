package io.github.nikhil914.riseby.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class ParseDefaults(
    val commuteMinutes: Int = 30,
    val prepMinutes: Int = 45,
)

data class ParsedAlarm(
    val wakeTime: LocalTime,
    /** Set for one-shot alarms, null for repeating ones. */
    val date: LocalDate?,
    val repeatDays: Set<DayOfWeek>,
    /** Arrival deadline time of day, when the text described one. */
    val deadline: LocalTime?,
    /** Minutes from wake time to deadline (0 when there is no deadline). */
    val deadlineOffsetMinutes: Int,
    val commuteMinutes: Int,
    val label: String,
    val explanation: String,
)

sealed interface ParseResult {
    data class Ok(val alarm: ParsedAlarm) : ParseResult
    data class Error(val message: String) : ParseResult
}

object DeadlineParser {

    const val EXAMPLES = "Try \"office by 9:30\", \"7:15 weekdays\", \"in 8 hours\" or \"tomorrow 6am\"."

    private const val UNIT = "(?:hours?|hrs?|h|minutes?|mins?|m)"
    private const val DUR = "(?:\\d+(?:\\.\\d+)?\\s*$UNIT(?![a-z])\\s*)+"
    private val durPart = Regex("(\\d+(?:\\.\\d+)?)\\s*($UNIT)(?![a-z])")

    private val commuteRe = listOf(
        Regex("\\bcommute\\s*(?:of|is|=)?\\s*($DUR)"),
        Regex("($DUR)\\s*(?:of\\s+)?(?:commute|travel|drive|ride)\\b"),
    )
    private val prepRe = listOf(
        Regex("\\b(?:get(?:ting)?\\s+ready|ready|prep|prepare)\\s*(?:time)?\\s*(?:of|is|in|=)?\\s*($DUR)"),
        Regex("($DUR)\\s*(?:to\\s+get\\s+ready|of\\s+prep|prep|ready)\\b"),
    )
    private val relativeRe = listOf(
        Regex("\\b(?:in|after)\\s+($DUR)"),
        Regex("\\b(?:sleep|nap)\\s+(?:for\\s+)?($DUR)"),
        Regex("($DUR)\\s*(?:of\\s+)?(?:sleep|nap|from\\s+now)\\b"),
    )
    private val halfHourRe = Regex("\\bin\\s+(?:half\\s+an|a\\s+half)\\s+hour\\b")

    private val dayNames = linkedMapOf(
        "monday" to DayOfWeek.MONDAY, "mon" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY, "tue" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY, "weds" to DayOfWeek.WEDNESDAY, "wed" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY, "thur" to DayOfWeek.THURSDAY,
        "thu" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "fri" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY, "sat" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY, "sun" to DayOfWeek.SUNDAY,
    )
    private val dayRe = Regex("\\b(${dayNames.keys.joinToString("|")})s?\\b")

    private val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    private val arrivalRe = Regex(
        "\\b(office|work|reach|arrive|arrival|meeting|standup|stand-up|shift|class|be\\s+at|be\\s+there|leave|start)\\b",
    )

    private val fmt = DateTimeFormatter.ofPattern("HH:mm")

    fun parse(input: String, now: LocalDateTime, defaults: ParseDefaults = ParseDefaults()): ParseResult {
        var s = " " + input.lowercase()
            .replace(Regex("[,;!?]"), " ")
            .replace("a.m.", "am")
            .replace("p.m.", "pm")
            .replace("o'clock", "")
            .replace(Regex("\\s+"), " ") + " "
        if (s.isBlank()) return ParseResult.Error("Type when you need to be up. $EXAMPLES")

        var commute = defaults.commuteMinutes
        var prep = defaults.prepMinutes
        var commuteGiven = false
        var prepGiven = false

        for (re in commuteRe) {
            val m = re.find(s) ?: continue
            commute = durationMinutes(m.groupValues[1])
            commuteGiven = true
            s = s.removeRange(m.range).let { " $it " }
            break
        }
        for (re in prepRe) {
            val m = re.find(s) ?: continue
            prep = durationMinutes(m.groupValues[1])
            prepGiven = true
            s = s.removeRange(m.range).let { " $it " }
            break
        }

        val isNap = Regex("\\bnap\\b").containsMatchIn(s)
        halfHourRe.find(s)?.let {
            return relative(now, 30, isNap)
        }
        for (re in relativeRe) {
            val m = re.find(s) ?: continue
            val minutes = durationMinutes(m.groupValues[1])
            if (minutes <= 0) return ParseResult.Error("That duration is zero. $EXAMPLES")
            if (minutes > 48 * 60) return ParseResult.Error("Keep it under 48 hours.")
            return relative(now, minutes, isNap)
        }

        // Repeat days and explicit days
        var repeat: Set<DayOfWeek> = emptySet()
        var explicitDate: LocalDate? = null
        when {
            Regex("\\b(weekdays?|mon\\s*-\\s*fri|monday\\s*(?:-|to)\\s*friday|working\\s+days|workdays)\\b")
                .containsMatchIn(s) -> repeat = weekdays
            Regex("\\b(every\\s*day|everyday|daily|each\\s+day|all\\s+days)\\b").containsMatchIn(s) ->
                repeat = DayOfWeek.entries.toSet()
            Regex("\\b(weekends?)\\b").containsMatchIn(s) -> repeat = weekend
        }
        s = s.replace(
            Regex(
                "\\b(every\\s*day|everyday|daily|each\\s+day|all\\s+days|weekdays?|weekends?|working\\s+days|workdays|" +
                    "mon\\s*-\\s*fri|monday\\s*(?:-|to)\\s*friday)\\b",
            ),
            " ",
        )
        if (repeat.isEmpty()) {
            val days = dayRe.findAll(s).mapNotNull { dayNames[it.groupValues[1]] }.toCollection(LinkedHashSet())
            val every = Regex("\\bevery\\b").containsMatchIn(s)
            if (days.size > 1 || (days.size == 1 && every)) {
                repeat = days
            } else if (days.size == 1) {
                val d = days.first()
                val next = Regex("\\bnext\\b").containsMatchIn(s)
                explicitDate = if (next && now.dayOfWeek == d) {
                    now.toLocalDate().plusWeeks(1)
                } else {
                    now.toLocalDate().with(TemporalAdjusters.nextOrSame(d))
                }
            }
        }
        s = s.replace(dayRe, " ")

        val tonight = Regex("\\b(tonight|evening)\\b").containsMatchIn(s)
        if (Regex("\\b(tomorrow|tmrw|tmr|tomorow|tommorow)\\b").containsMatchIn(s)) {
            explicitDate = now.toLocalDate().plusDays(1)
        } else if (Regex("\\b(today|tonight)\\b").containsMatchIn(s)) {
            explicitDate = now.toLocalDate()
        }

        val arrival = arrivalRe.find(s)?.groupValues?.get(1)
        val leaveMode = arrival == "leave"

        val time = findTime(s, tonight) ?: return ParseResult.Error("I couldn't find a time in that. $EXAMPLES")

        val isDeadline = arrival != null || commuteGiven || prepGiven
        val offset = when {
            !isDeadline -> 0
            leaveMode -> prep
            else -> commute + prep
        }
        val label = when {
            arrival == "office" || arrival == "work" -> "Office"
            arrival == "meeting" || arrival == "standup" || arrival == "stand-up" -> "Meeting"
            arrival == "shift" -> "Shift"
            arrival == "class" -> "Class"
            isDeadline -> "Be there"
            else -> "Wake up"
        }
        val wakeTime = time.minusMinutes(offset.toLong())

        val explanation = buildString {
            if (isDeadline) {
                append(if (leaveMode) "Leave at " else "$label at ")
                append(time.format(fmt))
                append(", minus ")
                if (!leaveMode) append("$commute min commute and ")
                append("$prep min getting ready")
                append(".")
            } else {
                append("Wake at ${time.format(fmt)}.")
            }
            if (repeat.isNotEmpty()) append(" Repeats ${describeDays(repeat)}.")
        }

        if (repeat.isNotEmpty()) {
            return ParseResult.Ok(
                ParsedAlarm(
                    wakeTime = wakeTime,
                    date = null,
                    repeatDays = repeat,
                    deadline = if (isDeadline) time else null,
                    deadlineOffsetMinutes = offset,
                    commuteMinutes = if (isDeadline && !leaveMode) commute else 0,
                    label = label,
                    explanation = explanation,
                ),
            )
        }

        val baseDate = explicitDate ?: now.toLocalDate()
        var target = LocalDateTime.of(baseDate, time)
        var wakeAt = target.minusMinutes(offset.toLong())
        if (!wakeAt.isAfter(now)) {
            if (explicitDate != null && explicitDate != now.toLocalDate()) {
                return ParseResult.Error("That time is already past.")
            }
            target = target.plusDays(1)
            wakeAt = wakeAt.plusDays(1)
        }
        return ParseResult.Ok(
            ParsedAlarm(
                wakeTime = wakeAt.toLocalTime(),
                date = wakeAt.toLocalDate(),
                repeatDays = emptySet(),
                deadline = if (isDeadline) target.toLocalTime() else null,
                deadlineOffsetMinutes = offset,
                commuteMinutes = if (isDeadline && !leaveMode) commute else 0,
                label = label,
                explanation = explanation,
            ),
        )
    }

    private fun relative(now: LocalDateTime, minutes: Int, nap: Boolean): ParseResult {
        val at = now.plusMinutes(minutes.toLong()).withSecond(0).withNano(0)
        return ParseResult.Ok(
            ParsedAlarm(
                wakeTime = at.toLocalTime(),
                date = at.toLocalDate(),
                repeatDays = emptySet(),
                deadline = null,
                deadlineOffsetMinutes = 0,
                commuteMinutes = 0,
                label = if (nap) "Nap" else "Wake up",
                explanation = "In ${formatMinutes(minutes)}, at ${at.toLocalTime().format(fmt)}.",
            ),
        )
    }

    internal fun durationMinutes(text: String): Int {
        var total = 0.0
        for (m in durPart.findAll(text)) {
            val value = m.groupValues[1].toDouble()
            total += if (m.groupValues[2].startsWith("h")) value * 60 else value
        }
        return Math.round(total).toInt()
    }

    private fun findTime(s: String, evening: Boolean): LocalTime? {
        if (Regex("\\bnoon\\b|\\bmidday\\b").containsMatchIn(s)) return LocalTime.NOON
        if (Regex("\\bmidnight\\b").containsMatchIn(s)) return LocalTime.MIDNIGHT

        Regex("\\bhalf\\s+past\\s+(\\d{1,2})\\b\\s*(am|pm)?").find(s)?.let {
            return build(it.groupValues[1].toInt(), 30, it.groupValues[2], evening)
        }
        Regex("\\bquarter\\s+past\\s+(\\d{1,2})\\b\\s*(am|pm)?").find(s)?.let {
            return build(it.groupValues[1].toInt(), 15, it.groupValues[2], evening)
        }
        Regex("\\bquarter\\s+to\\s+(\\d{1,2})\\b\\s*(am|pm)?").find(s)?.let {
            val h = build(it.groupValues[1].toInt(), 0, it.groupValues[2], evening) ?: return null
            return h.minusMinutes(15)
        }
        Regex("(?<![\\d.])(\\d{1,2})[:.](\\d{2})(?![\\d.])\\s*(am|pm)?").find(s)?.let {
            return build(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3], evening)
        }
        Regex("(?<![\\d.])(\\d{1,2})\\s*(am|pm)\\b").find(s)?.let {
            return build(it.groupValues[1].toInt(), 0, it.groupValues[2], evening)
        }
        Regex("(?<![\\d.])(\\d{3,4})(?![\\d.])\\s*(am|pm)?").find(s)?.let {
            val v = it.groupValues[1].toInt()
            return build(v / 100, v % 100, it.groupValues[2], evening)
        }
        Regex("(?<![\\d.])(\\d{1,2})(?![\\d.:])").find(s)?.let {
            return build(it.groupValues[1].toInt(), 0, "", evening)
        }
        return null
    }

    private fun build(hourIn: Int, minute: Int, suffix: String, evening: Boolean): LocalTime? {
        if (minute !in 0..59) return null
        var hour = hourIn
        when (suffix) {
            "am" -> {
                if (hour !in 1..12) return null
                if (hour == 12) hour = 0
            }
            "pm" -> {
                if (hour !in 1..12) return null
                if (hour != 12) hour += 12
            }
            else -> {
                if (hour !in 0..23) return null
                if (evening && hour in 1..11) hour += 12
            }
        }
        return LocalTime.of(hour, minute)
    }

    fun describeDays(days: Set<DayOfWeek>): String = when {
        days.size == 7 -> "every day"
        days == weekdays -> "on weekdays"
        days == weekend -> "on weekends"
        else -> "on " + days.sorted().joinToString(", ") {
            it.name.lowercase().replaceFirstChar(Char::uppercase).take(3)
        }
    }

    fun formatMinutes(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }
}
