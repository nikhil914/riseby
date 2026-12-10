package io.github.nikhil914.riseby.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeadlineParserTest {

    // Thursday evening
    private val now = LocalDateTime.of(2026, 12, 10, 22, 0)
    private val defaults = ParseDefaults(commuteMinutes = 30, prepMinutes = 45)

    private fun ok(text: String): ParsedAlarm {
        val r = DeadlineParser.parse(text, now, defaults)
        assertIs<ParseResult.Ok>(r, "Expected '$text' to parse, got $r")
        return r.alarm
    }

    private fun time(h: Int, m: Int) = LocalTime.of(h, m)
    private val tomorrow = LocalDate.of(2026, 12, 11)

    @Test fun plainTimes() {
        assertEquals(time(7, 0), ok("7").wakeTime)
        assertEquals(time(7, 30), ok("7:30").wakeTime)
        assertEquals(time(7, 30), ok("7.30").wakeTime)
        assertEquals(time(7, 30), ok("730").wakeTime)
        assertEquals(time(7, 30), ok("0730").wakeTime)
        assertEquals(time(6, 0), ok("6am").wakeTime)
        assertEquals(time(6, 15), ok("wake me up at 6:15 am").wakeTime)
        assertEquals(time(12, 0), ok("noon").wakeTime)
        assertEquals(time(7, 30), ok("half past 7").wakeTime)
        assertEquals(time(7, 15), ok("quarter past 7").wakeTime)
        assertEquals(time(7, 45), ok("quarter to 8").wakeTime)
    }

    @Test fun passedTimeRollsToTomorrow() {
        val a = ok("7:00")
        assertEquals(tomorrow, a.date)
        assertTrue(a.repeatDays.isEmpty())
        assertNull(a.deadline)
    }

    @Test fun pmAndToday() {
        val a = ok("today 11:30 pm")
        assertEquals(time(23, 30), a.wakeTime)
        assertEquals(LocalDate.of(2026, 12, 10), a.date)
    }

    @Test fun officeDeadlineSubtractsCommuteAndPrep() {
        val a = ok("office by 9:30")
        assertEquals(time(8, 15), a.wakeTime)
        assertEquals(time(9, 30), a.deadline)
        assertEquals(75, a.deadlineOffsetMinutes)
        assertEquals(30, a.commuteMinutes)
        assertEquals("Office", a.label)
        assertEquals(tomorrow, a.date)
    }

    @Test fun inlineCommuteAndPrepOverrides() {
        val a = ok("reach office 9:30 commute 40m ready 20 min")
        assertEquals(time(8, 30), a.wakeTime)
        val b = ok("9:00 meeting, 1h commute")
        assertEquals(time(7, 15), b.wakeTime)
        assertEquals("Meeting", b.label)
    }

    @Test fun leaveSubtractsOnlyPrep() {
        val a = ok("leave at 8")
        assertEquals(time(7, 15), a.wakeTime)
        assertEquals(0, a.commuteMinutes)
    }

    @Test fun relativeTimes() {
        val a = ok("in 8 hours")
        assertEquals(LocalDateTime.of(2026, 12, 11, 6, 0), LocalDateTime.of(a.date, a.wakeTime))
        assertEquals(time(23, 30), ok("in 1h30m").wakeTime)
        assertEquals(time(22, 20), ok("in 20 min").wakeTime)
        assertEquals(time(5, 30), ok("sleep 7.5h").wakeTime)
        assertEquals(time(6, 0), ok("8 hours sleep").wakeTime)
        assertEquals("Nap", ok("nap 20 min").label)
        assertEquals(time(22, 30), ok("in half an hour").wakeTime)
    }

    @Test fun repeatDays() {
        val a = ok("7:15 weekdays")
        assertEquals(5, a.repeatDays.size)
        assertNull(a.date)
        assertEquals(DayOfWeek.entries.toSet(), ok("6:30 every day").repeatDays)
        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), ok("weekends 9").repeatDays)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), ok("mon wed fri 6:00").repeatDays)
        val office = ok("office by 9 on weekdays")
        assertEquals(time(7, 45), office.wakeTime)
        assertEquals(5, office.repeatDays.size)
    }

    @Test fun namedDaysAndTomorrow() {
        val a = ok("monday 7am")
        assertEquals(LocalDate.of(2026, 12, 14), a.date)
        val b = ok("meeting at 10 tomorrow")
        assertEquals(tomorrow, b.date)
        assertEquals(time(8, 45), b.wakeTime)
        assertEquals(time(5, 0), ok("tomorrow 5").wakeTime)
    }

    @Test fun errors() {
        assertIs<ParseResult.Error>(DeadlineParser.parse("whenever", now, defaults))
        assertIs<ParseResult.Error>(DeadlineParser.parse("", now, defaults))
        assertIs<ParseResult.Error>(DeadlineParser.parse("25:00", now, defaults))
    }
}
