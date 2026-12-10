package io.github.nikhil914.riseby.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogicTest {
    private val thu = LocalDateTime.of(2026, 12, 10, 22, 0)
    private val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )

    @Test fun nextTriggerSkipsWeekendAndHandled() {
        val t = LocalTime.of(7, 0)
        assertEquals(LocalDateTime.of(2026, 12, 11, 7, 0), Schedule.nextTrigger(t, weekdays, null, null, thu))
        val handled = LocalDateTime.of(2026, 12, 11, 7, 0)
        assertEquals(LocalDateTime.of(2026, 12, 14, 7, 0), Schedule.nextTrigger(t, weekdays, null, handled, thu))
    }

    @Test fun oneShotTrigger() {
        val t = LocalTime.of(7, 0)
        val d = LocalDate.of(2026, 12, 11)
        assertEquals(LocalDateTime.of(d, t), Schedule.nextTrigger(t, emptySet(), d, null, thu))
        assertNull(Schedule.nextTrigger(t, emptySet(), d, LocalDateTime.of(d, t), thu))
        assertNull(Schedule.nextTrigger(t, emptySet(), LocalDate.of(2026, 12, 9), null, thu))
    }

    @Test fun snoozeLimits() {
        val occ = LocalDateTime.of(2026, 12, 11, 8, 15)
        // Office at 9:30 with 30 min commute: leave 9:00, last snooze ring 8:50.
        val latest = SnoozePolicy.latestSafe(occ, 75, 30)
        assertEquals(LocalDateTime.of(2026, 12, 11, 8, 50), latest)
        assertIs<SnoozeDecision.Allowed>(SnoozePolicy.decide(0, 3, 5, occ, latest))
        assertIs<SnoozeDecision.Denied>(SnoozePolicy.decide(3, 3, 5, occ, latest))
        assertIs<SnoozeDecision.Denied>(SnoozePolicy.decide(1, 3, 5, occ.plusMinutes(31), latest))
        assertIs<SnoozeDecision.Allowed>(SnoozePolicy.decide(1, 3, 5, occ.plusMinutes(30), latest))
        assertNull(SnoozePolicy.latestSafe(occ, 0, 0))
        val allowed = SnoozePolicy.decide(0, 3, 5, occ, null)
        assertIs<SnoozeDecision.Allowed>(allowed)
        assertEquals(2, allowed.remaining)
    }

    @Test fun sessionFlow() {
        val occ = LocalDateTime.of(2026, 12, 11, 7, 0)
        var s = WakeSession.start(1, occ)
        s = s.snooze(occ.plusMinutes(5))
        assertEquals(Phase.SNOOZED, s.phase)
        assertEquals(1, s.snoozesUsed)
        s = s.ringAgain()
        s = s.dismissed(occ.plusMinutes(9))
        assertEquals(Phase.CHECK_PENDING, s.phase)
        s = s.checkStarted(occ.plusMinutes(10)).checkMissed()
        assertEquals(Phase.RINGING, s.phase)
        s = s.dismissed(occ.plusMinutes(15)).checkStarted(occ.plusMinutes(16)).confirmedAwake()
        assertEquals(Phase.DONE, s.phase)
        assertTrue(!s.isActive)
        val closed = s
        assertFailsWith<IllegalStateException> { closed.ringAgain() }
        assertEquals(Phase.DONE, WakeSession.start(1, occ).dismissed(null).phase)
    }

    @Test fun challengesAreCorrect() {
        val g = ChallengeGenerator(Random(42))
        repeat(200) {
            for (d in Difficulty.entries) {
                val p = g.next(d)
                val expr = p.text.replace("−", "-").replace("×", "*")
                assertEquals(eval(expr), p.answer, expr)
            }
        }
    }

    private fun eval(expr: String): Int {
        val parts = expr.split(" ")
        var terms = mutableListOf<Int>()
        var ops = mutableListOf<String>()
        terms.add(parts[0].toInt())
        var i = 1
        while (i < parts.size) {
            val op = parts[i]
            val v = parts[i + 1].toInt()
            if (op == "*") terms[terms.size - 1] = terms.last() * v else { ops.add(op); terms.add(v) }
            i += 2
        }
        var r = terms[0]
        ops.forEachIndexed { j, op -> r = if (op == "+") r + terms[j + 1] else r - terms[j + 1] }
        return r
    }

    @Test fun bedtimes() {
        val wake = LocalDateTime.of(2026, 12, 11, 7, 0)
        val b = SleepPlanner.bedtimes(wake)
        assertEquals(LocalDateTime.of(2026, 12, 10, 21, 45), b[0].at)
        assertEquals(LocalDateTime.of(2026, 12, 10, 23, 15), b[1].at)
        assertEquals(8 * 60 + 45L, SleepPlanner.sleepIfNow(thu, wake).toMinutes())
    }
}
