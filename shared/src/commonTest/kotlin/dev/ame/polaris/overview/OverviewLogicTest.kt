package dev.ame.polaris.overview

import dev.ame.polaris.calendar.CalendarEvent
import dev.ame.polaris.schedule.ScheduleBlock
import dev.ame.polaris.tasks.Task
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverviewLogicTest {

    private val today = LocalDate(2026, 11, 9)

    private fun block(title: String, start: Int, end: Int) =
        ScheduleBlock(title, title, LocalTime(start, 0), LocalTime(end, 0), days = 127, createdAt = 0)

    @Test
    fun greetings() {
        // Every hour has a greeting, with the name in it
        for (hour in 0..23) assert("Ame" in greetingFor(hour, today)) { "hour $hour" }
        // Late night gets late-night lines, morning gets morning ones
        assert(greetingFor(1, today) != greetingFor(9, today))
        // Same all day, so it doesn't flicker
        assertEquals(greetingFor(9, today), greetingFor(10, today))
    }

    @Test
    fun nowAndNextFindsCurrentAndFollowingBlock() {
        val blocks = listOf(block("Gym", 7, 8), block("Work", 9, 17), block("Dinner", 18, 19))
        val result = nowAndNext(blocks, LocalTime(9, 30))
        assertEquals("Work", result.now?.title)
        assertEquals("Dinner", result.next?.title)
    }

    @Test
    fun betweenBlocksThereIsOnlyANext() {
        val result = nowAndNext(listOf(block("Gym", 7, 8), block("Work", 9, 17)), LocalTime(8, 30))
        assertNull(result.now)
        assertEquals("Work", result.next?.title)
    }

    @Test
    fun finishedEventsTodayAreHidden() {
        val events = listOf(
            CalendarEvent("1", "Breakfast meeting", today, LocalTime(8, 0), LocalTime(9, 0), createdAt = 1),
            CalendarEvent("2", "Holiday", today, createdAt = 2),
            CalendarEvent("3", "Call", today, LocalTime(15, 0), createdAt = 3),
            CalendarEvent("4", "Tomorrow early", LocalDate(2026, 11, 10), LocalTime(7, 0), createdAt = 4),
        )
        val shown = upcomingEvents(events, today, LocalTime(12, 0))
        assertEquals(listOf("Holiday", "Call", "Tomorrow early"), shown.map { it.title })
    }

    // ---- Countdowns ----

    @Test
    fun countdownWording() {
        assertEquals("now", countdown(0))
        assertEquals("in 25 min", countdown(25))
        assertEquals("in 2 h", countdown(120))
        assertEquals("in 2 h 10 min", countdown(130))
        assertEquals("tomorrow", countdown(24 * 60 + 5))
        assertEquals("in 3 days", countdown(3 * 24 * 60))
    }

    @Test
    fun timeLeftInTheCurrentBlock() {
        assertEquals("1 h 20 min left", timeLeft(LocalTime(15, 40), LocalTime(17, 0)))
        assertEquals("5 min left", timeLeft(LocalTime(16, 55), LocalTime(17, 0)))
    }

    // ---- Idle lines ----

    @Test
    fun idleLineStaysTheSameAllHourAndChangesNextHour() {
        assertEquals(idleLine(today, 14), idleLine(today, 14))
        assert(idleLine(today, 14) != idleLine(today, 15))
        assert(idleLine(today, 9) in IdleLines)
    }

    // ---- What Overview shows ----

    @Test
    fun headlineIsNowThenNextThenIdle() {
        val blocks = listOf(block("Gym", 7, 8), block("Work", 9, 17))
        assertEquals(Headline("Work", "Until 17:00, 2 h left"), headline(blocks, today, LocalTime(15, 0)))
        assertEquals(Headline("Work", "At 09:00, in 30 min"), headline(blocks, today, LocalTime(8, 30)))
        assertEquals(Headline(idleLine(today, 20), null), headline(blocks, today, LocalTime(20, 0)))
    }

    @Test
    fun comingUpMixesEverythingSoonestFirst() {
        val blocks = listOf(block("Work", 9, 17), block("Dinner", 19, 20))
        val events = listOf(
            CalendarEvent("a", "Call", today, LocalTime(18, 0), createdAt = 1),
            CalendarEvent("b", "Trip", LocalDate(2026, 11, 20), createdAt = 2),
        )
        val tasks = listOf(
            Task("1", "Rent", due = LocalDate(2026, 11, 8), createdAt = 1),
            Task("2", "Report", due = LocalDate(2026, 11, 10), createdAt = 2),
        )

        val items = comingUp(blocks, events, tasks, today, LocalTime(12, 0), limit = 5)

        // Work is on now, so it's the headline and not repeated here
        assertEquals(
            listOf("Rent" to "Overdue", "Call" to "18:00", "Dinner" to "19:00", "Report" to "Tomorrow", "Trip" to "20 Nov"),
            items.map { it.title to it.whenLabel },
        )
        assertEquals(2, comingUp(blocks, events, tasks, today, LocalTime(12, 0), limit = 2).size)
    }

    @Test
    fun shortDayLabels() {
        assertEquals("Today", shortDayLabel(today, today))
        assertEquals("Thu", shortDayLabel(LocalDate(2026, 11, 12), today))
        assertEquals("16 Nov", shortDayLabel(LocalDate(2026, 11, 16), today)) // same weekday: say the date
    }
}
