package dev.ame.polaris.overview

import dev.ame.polaris.Page
import dev.ame.polaris.calendar.CalendarEvent
import dev.ame.polaris.schedule.ScheduleBlock
import dev.ame.polaris.schedule.isHappeningAt
import dev.ame.polaris.tasks.Task
import dev.ame.polaris.util.hhmm
import dev.ame.polaris.util.shortDate
import dev.ame.polaris.util.titleCase
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

// Pure logic for the Overview page: no UI, no database, easy to test.

/** How many upcoming things Overview lists: the closest few, however far ahead. */
const val ComingCount = 4

/**
 * The greeting at the top of Overview, by time of day. Each part of the day has a few
 * versions; "%s" is where the name goes. Add your own lines to any list.
 */
private val Greetings: List<Pair<IntRange, List<String>>> = listOf(
    0..3 to listOf(
        "Still up, %s?",
        "Burning the midnight oil, %s?",
        "Night owl mode, %s",
        "The stars are out, %s",
        "Shouldn't you be asleep, %s?",
    ),
    4..5 to listOf(
        "Up before the sun, %s",
        "Early bird, %s",
        "The world's still quiet, %s",
    ),
    6..11 to listOf(
        "Good morning, %s",
        "Rise and shine, %s",
        "Morning, %s. Coffee first",
        "Fresh day, %s",
        "Let's get going, %s",
    ),
    12..13 to listOf(
        "Good afternoon, %s",
        "Lunch o'clock, %s",
        "Halfway there, %s",
    ),
    14..17 to listOf(
        "Good afternoon, %s",
        "Keep it rolling, %s",
        "Afternoon push, %s",
        "Still going strong, %s?",
    ),
    18..20 to listOf(
        "Good evening, %s",
        "Evening, %s",
        "Day's winding down, %s",
    ),
    21..23 to listOf(
        "Winding down, %s?",
        "Almost bedtime, %s",
        "Good evening, %s",
        "Rest up, %s",
    ),
)

/**
 * The greeting for [hour] (0–23). Which version you get depends on [today], so it stays
 * the same all day (no flickering as the screen refreshes) and changes the next day.
 */
fun greetingFor(hour: Int, today: LocalDate, name: String = "Ame"): String {
    val options = Greetings.first { hour in it.first }.second
    val pick = (today.toEpochDays() % options.size).toInt().let { if (it < 0) it + options.size else it }
    return options[pick].replace("%s", name)
}

/** The block happening now (if any) and the next one to start today (if any). */
data class NowAndNext(val now: ScheduleBlock?, val next: ScheduleBlock?)

fun nowAndNext(blocks: List<ScheduleBlock>, time: LocalTime): NowAndNext =
    NowAndNext(
        now = blocks.firstOrNull { it.isHappeningAt(time) },
        next = blocks.filter { it.start > time }.minByOrNull { it.start },
    )

/**
 * Events worth showing: everything in the coming days, minus today's timed events
 * that are already over. All-day events stay for the whole day.
 */
fun upcomingEvents(events: List<CalendarEvent>, today: LocalDate, time: LocalTime): List<CalendarEvent> =
    events.filterNot { event ->
        val finished = event.end ?: event.start
        event.date == today && finished != null && finished <= time
    }

// ---------- Countdowns ----------

/** "now", "in 25 min", "in 2 h 10 min", "tomorrow", "in 3 days" */
fun countdown(minutes: Long): String {
    if (minutes <= 0) return "now"
    if (minutes < 60) return "in $minutes min"
    if (minutes < 24 * 60) {
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0L) "in $h h" else "in $h h $m min"
    }
    val days = minutes / (24 * 60)
    return if (days == 1L) "tomorrow" else "in $days days"
}

/** "45 min left", "1 h 20 min left" (for the block happening now). */
fun timeLeft(now: LocalTime, end: LocalTime): String {
    val minutes = ((end.toSecondOfDay() - now.toSecondOfDay()) / 60).coerceAtLeast(0)
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min left"
        m == 0 -> "$h h left"
        else -> "$h h $m min left"
    }
}

// ---------- When there's nothing next ----------

/** Shown in big type when nothing else is on today. One per hour, so it changes during the day. */
val IdleLines = listOf(
    "Nothing next. Touch grass.",
    "Zero obligations detected.",
    "Clear skies ahead.",
    "The rest of today is yours.",
    "System idle. Carry on.",
    "No plans. Main character energy.",
    "Free as a bird.",
    "Nothing queued. Go wander.",
)

/** The idle line for this hour of this day (the same all hour, a different one the next). */
fun idleLine(today: LocalDate, hour: Int): String {
    val slot = today.toEpochDays() * 24 + hour
    return IdleLines[(slot % IdleLines.size).toInt().let { if (it < 0) it + IdleLines.size else it }]
}

// ---------- What Overview shows ----------

/** The one thing in big type, and a quiet line above it. */
data class Headline(val title: String, val detail: String?)

/** What's on now; if nothing is, what's next today; if nothing is, an idle line. */
fun headline(blocks: List<ScheduleBlock>, today: LocalDate, now: LocalTime): Headline {
    val (current, next) = nowAndNext(blocks, now)
    return when {
        current != null -> Headline(current.title, "Until ${hhmm(current.end)}, ${timeLeft(now, current.end)}")
        next != null -> {
            val minutes = ((next.start.toSecondOfDay() - now.toSecondOfDay()) / 60).toLong()
            Headline(next.title, "At ${hhmm(next.start)}, ${countdown(minutes)}")
        }
        else -> Headline(idleLine(today, now.hour), null)
    }
}

/** One line in the list under the headline. [urgent]: an overdue task, or an event happening now. */
data class ComingItem(val title: String, val whenLabel: String, val page: Page, val urgent: Boolean = false)

/**
 * The next few blocks, events and tasks in one list, soonest first. Leaves out whatever
 * the headline already shows. Overdue tasks come first, being the most pressing.
 */
fun comingUp(
    blocks: List<ScheduleBlock>,
    events: List<CalendarEvent>,
    tasks: List<Task>,
    today: LocalDate,
    now: LocalTime,
    limit: Int = ComingCount,
): List<ComingItem> {
    val (current, next) = nowAndNext(blocks, now)
    val inHeadline = current ?: next
    // Sorted by day, then by time; things without a time come first in their day
    fun moment(date: LocalDate, time: LocalTime?) = date.toEpochDays() * 86_400L + (time?.toSecondOfDay() ?: 0)

    val fromBlocks = blocks.filter { it.start > now && it.id != inHeadline?.id }
        .map { moment(today, it.start) to ComingItem(it.title, hhmm(it.start), Page.Schedule) }
    val fromEvents = upcomingEvents(events, today, now).map { event ->
        val start = event.start
        val label = when {
            event.date > today -> shortDayLabel(event.date, today)
            event.date < today || start == null -> "Today"
            start <= now -> "Now"
            else -> hhmm(start)
        }
        moment(maxOf(event.date, today), start.takeIf { event.date >= today }) to
            ComingItem(event.title, label, Page.Calendar, urgent = label == "Now")
    }
    val fromTasks = tasks.mapNotNull { task ->
        val due = task.due ?: return@mapNotNull null
        val label = if (due < today) "Overdue" else shortDayLabel(due, today)
        moment(due, null) to ComingItem(task.title, label, Page.Tasks, urgent = due < today)
    }
    return (fromBlocks + fromEvents + fromTasks).sortedBy { it.first }.take(limit).map { it.second }
}

/** "Today", "Tomorrow", "Fri" within a week, otherwise "12 Nov". */
fun shortDayLabel(date: LocalDate, today: LocalDate): String {
    val days = date.toEpochDays() - today.toEpochDays()
    return when {
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        days in 2..6 -> date.dayOfWeek.name.take(3).titleCase()
        else -> shortDate(date)
    }
}
