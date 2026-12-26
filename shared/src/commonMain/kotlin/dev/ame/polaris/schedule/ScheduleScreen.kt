package dev.ame.polaris.schedule

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import dev.ame.polaris.Palette
import dev.ame.polaris.ui.AddButton
import dev.ame.polaris.ui.EmptyState
import dev.ame.polaris.ui.HoldToDeleteButton
import dev.ame.polaris.ui.LocalBottomSpace
import dev.ame.polaris.ui.ReadableWidth
import dev.ame.polaris.ui.StarMark
import dev.ame.polaris.ui.WordTab
import dev.ame.polaris.ui.holdToDelete
import dev.ame.polaris.ui.layoutOutset
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ame.polaris.ui.DateArrows
import dev.ame.polaris.ui.LocalUndo
import dev.ame.polaris.ui.PageHeader
import dev.ame.polaris.ui.PagePadding
import dev.ame.polaris.ui.PolarisIcons
import dev.ame.polaris.ui.TimeButton
import dev.ame.polaris.ui.rememberCurrentTime
import dev.ame.polaris.util.hhmm
import dev.ame.polaris.util.WeekOrder
import dev.ame.polaris.util.shortDate
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import dev.ame.polaris.calendar.CalendarEvent
import dev.ame.polaris.calendar.EventDao
import dev.ame.polaris.calendar.EventDialog
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke

/** How tall one hour is on the timeline. The whole day is 24 × this. */
private val HourHeight = 64.dp

/** Space on the left for the "9 AM" labels. */
private val Gutter = 56.dp

/** Blocks are never drawn shorter than this, so even a 5-minute block can be tapped. */
private val MinBlockHeight = 22.dp

@Composable
fun ScheduleScreen(
    dao: ScheduleDao,
    eventDao: EventDao,
    modifier: Modifier = Modifier,
    vm: ScheduleViewModel = viewModel { ScheduleViewModel(dao, eventDao) },
) {
    val state by vm.state.collectAsState()
    val now by rememberCurrentTime()
    val isWeek = state.view == ScheduleView.Week

    var dialog by remember { mutableStateOf<DialogTarget?>(null) }
    var seriesChange by remember { mutableStateOf<SeriesChange?>(null) }
    var editingEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    val undo = LocalUndo.current

    fun deleteBlock(block: ScheduleBlock) {
        vm.delete(block.id)
        undo.offer("Block deleted") { vm.restore(block) }
    }

    fun deleteSeries(block: ScheduleBlock, day: LocalDate, scope: SeriesScope) {
        vm.deleteSeries(block, day, scope)
        val what = when (scope) {
            SeriesScope.ThisDay -> "for ${shortDate(day)}"
            SeriesScope.Following -> "from ${shortDate(day)} on"
            SeriesScope.All -> "on all days"
        }
        // Undo puts the block back exactly as it was (series dates and all)
        undo.offer("Deleted \"${block.title}\" $what") { vm.restore(block) }
    }

    // When the week changes, scroll so the useful part shows: an hour before
    // now when today is on screen, otherwise 7 AM. (Waits until there's room to scroll.)
    val scroll = rememberScrollState()
    val hourPx = with(LocalDensity.current) { HourHeight.toPx() }
    val todayShown = state.days.any { it.date == state.today }
    LaunchedEffect(state.days.first().date, state.view) {
        if (!isWeek) return@LaunchedEffect // Day view is a plain list
        snapshotFlow { scroll.maxValue }.first { it > 0 }
        val hour = if (todayShown) (now.hour - 1).coerceAtLeast(0) else 7
        scroll.animateScrollTo((hour * hourPx).toInt())
    }

    Column(modifier.fillMaxSize().padding(start = PagePadding, end = PagePadding, top = PagePadding)) {
        // Header: what's shown, and moving between days / weeks
        PageHeader(
            "Schedule",
            subtitle = when {
                isWeek -> "${weekLabel(state.days.map { it.date })}"
                state.isToday -> "Today, ${shortDate(state.date)}"
                else -> "${state.date.dayOfWeek.shortName()}, ${shortDate(state.date)}"
            },
        ) {
            DateArrows(onToday = vm::goToToday, onPrevious = vm::previous, onNext = vm::next)
        }
        Spacer(Modifier.height(12.dp))
        // Text buttons pad their word by 12 dp; this lines "Day" up with the title
        Row(Modifier.layoutOutset(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WordTab("Day", selected = !isWeek, onClick = { vm.setView(ScheduleView.Day) })
            WordTab("Week", selected = isWeek, onClick = { vm.setView(ScheduleView.Week) })
            Spacer(Modifier.weight(1f))
            AddButton("Add block", onClick = { dialog = DialogTarget.New(LocalTime(9, 0), state.date, repeatOnTappedDay = false) })
        }
        Spacer(Modifier.height(8.dp))

        if (!isWeek) {
            DayList(
                day = state.days.first(),
                today = state.today,
                now = now,
                onBlockClick = { dialog = DialogTarget.Edit(it, state.date) },
                onBlockDelete = { block ->
                    // A repeating block: just this day. (All days, or from here on, are in its dialog.)
                    if (block.repeats) deleteSeries(block, state.date, SeriesScope.ThisDay) else deleteBlock(block)
                },
                onEventClick = { editingEvent = it },
                onEventDelete = { event ->
                    vm.deleteEvent(event.id)
                    undo.offer("Event deleted") { vm.restoreEvent(event) }
                },
                modifier = Modifier.weight(1f).widthIn(max = ReadableWidth),
            )
        } else {
            WeekHeader(state.days.map { it.date }, state.today, onDayClick = vm::openDay, modifier = Modifier.fillMaxWidth())
            // All-day events don't have a place on the timeline, so they get a strip above it
            if (state.days.any { it.allDayEvents.isNotEmpty() }) {
                AllDayStrip(state.days, onEventClick = { editingEvent = it }, modifier = Modifier.fillMaxWidth())
            }
            TimelineGrid(
                columns = state.days,
                today = state.today,
                now = now,
                scroll = scroll,
                onBlockClick = { block, day -> dialog = DialogTarget.Edit(block, day) },
                onEventClick = { editingEvent = it },
                // In Week view you're usually building your routine, so a block added by
                // tapping repeats on that weekday by default (you can switch it to Once).
                onEmptyTap = { day, time -> dialog = DialogTarget.New(time, day, repeatOnTappedDay = true) },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }

    dialog?.let { target ->
        val edit = target as? DialogTarget.Edit
        val existing = edit?.block
        val new = target as? DialogTarget.New
        val day = new?.day ?: edit?.day ?: state.date
        BlockDialog(
            existing = existing,
            initialStart = new?.start ?: LocalTime(9, 0),
            initialDays = if (new?.repeatOnTappedDay == true) setOf(day.dayOfWeek) else emptySet(),
            viewedDate = day,
            onDismiss = { dialog = null },
            onSave = { title, start, end, days, remind ->
                dialog = null
                if (existing != null && existing.repeats) {
                    // A repeating block: ask whether this is for this day, the rest, or all days
                    seriesChange = SeriesChange(existing, day, BlockFields(title, start, end, days.toBits(), remind))
                } else {
                    vm.save(existing, title, start, end, days, onDate = day, remindMinutesBefore = remind)
                }
            },
            onDelete = existing?.let { block ->
                { scope ->
                    dialog = null
                    if (block.repeats) deleteSeries(block, day, scope) else deleteBlock(block)
                }
            },
        )
    }

    seriesChange?.let { change ->
        SeriesScopeDialog(
            day = change.day,
            onDismiss = { seriesChange = null },
            onPick = { scope ->
                seriesChange = null
                vm.saveSeries(change.block, change.day, scope, change.fields)
            },
        )
    }

    editingEvent?.let { event ->
        EditEventDialog(event, vm, onDone = { editingEvent = null })
    }
}

@Composable
private fun EditEventDialog(
    event: CalendarEvent,
    vm: ScheduleViewModel,
    onDone: () -> Unit,
) {
    val undo = LocalUndo.current
    EventDialog(
        existing = event,
        date = event.date,
        onDismiss = onDone,
        onSave = { title, date, start, end, endDate ->
            vm.saveEvent(event, title, date, start, end, endDate)
            onDone()
        },
        onDelete = {
            onDone()
            vm.deleteEvent(event.id)
            undo.offer("Event deleted") { vm.restoreEvent(event) }
        },
    )
}

private sealed interface DialogTarget {
    /**
     * Adding a block on [day], starting at [start] (where you tapped, or 9:00 from the button).
     * [repeatOnTappedDay]: start with "repeats every <that weekday>" selected.
     */
    data class New(val start: LocalTime, val day: LocalDate, val repeatOnTappedDay: Boolean) : DialogTarget
    /** Editing [block], opened from [day] (matters for "this day only" on repeating blocks). */
    data class Edit(val block: ScheduleBlock, val day: LocalDate) : DialogTarget
}

/** An edit to a repeating block, waiting for "this day / following / all days". */
private data class SeriesChange(val block: ScheduleBlock, val day: LocalDate, val fields: BlockFields)

/** "Change repeating block: This day only, This and following days, All days". */
@Composable
private fun SeriesScopeDialog(
    day: LocalDate,
    onDismiss: () -> Unit,
    onPick: (SeriesScope) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change repeating block") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This block repeats. Which days should this apply to?",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(4.dp))
                ScopeOption("This day only", shortDate(day), onClick = { onPick(SeriesScope.ThisDay) })
                ScopeOption("This and following days", "from ${shortDate(day)} on", onClick = { onPick(SeriesScope.Following) })
                ScopeOption("All days", "the whole series", onClick = { onPick(SeriesScope.All) })
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One choice in the "which days?" dialog. */
@Composable
private fun ScopeOption(label: String, detail: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Palette.Text)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

// ---------- Day view ----------

/**
 * One day as a plain list: a time, a title, and a small star next to what's on now.
 * Tap to edit, hold to delete.
 */
@Composable
private fun DayList(
    day: ScheduleDay,
    today: LocalDate,
    now: LocalTime,
    onBlockClick: (ScheduleBlock) -> Unit,
    onBlockDelete: (ScheduleBlock) -> Unit,
    onEventClick: (CalendarEvent) -> Unit,
    onEventDelete: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = day.entries.sortedBy { it.start }
    if (entries.isEmpty() && day.allDayEvents.isEmpty()) {
        EmptyState("Nothing scheduled", "Tap + to add a block.", modifier)
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(top = 8.dp, bottom = LocalBottomSpace.current)) {
        items(day.allDayEvents, key = { "a-${it.id}" }) { event ->
            DayRow("All day", event.title, null, Palette.Soft, false, { onEventClick(event) }, { onEventDelete(event) }, Modifier.animateItem())
        }
        items(entries, key = { if (it is TimelineEntry.Block) "b-${it.block.id}" else "e-${(it as TimelineEntry.Event).event.id}" }) { entry ->
            val isNow = day.date == today && now >= entry.start && now < entry.end
            val isPast = day.date < today || (day.date == today && entry.end <= now)
            val color = if (isNow) Palette.Text else if (isPast) Palette.Done else Palette.Soft
            when (entry) {
                is TimelineEntry.Block -> DayRow(
                    hhmm(entry.start), entry.block.title,
                    detail = "Until ${hhmm(entry.end)}" + if (entry.block.repeats) ", ${repeatLabel(entry.block.days).lowercaseFirst()}" else "",
                    color, isNow, { onBlockClick(entry.block) }, { onBlockDelete(entry.block) }, Modifier.animateItem(),
                )
                is TimelineEntry.Event -> DayRow(
                    hhmm(entry.start), entry.event.title,
                    detail = "Until ${hhmm(entry.end)}, event",
                    color, isNow, { onEventClick(entry.event) }, { onEventDelete(entry.event) }, Modifier.animateItem(),
                )
            }
        }
    }
}

/** "Every day" -> "every day", but "Mon, Wed" stays as it is. */
private fun String.lowercaseFirst(): String =
    if (startsWith("Every") || startsWith("Week")) replaceFirstChar { it.lowercase() } else this

@Composable
private fun DayRow(
    time: String,
    title: String,
    detail: String?,
    color: Color,
    isNow: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().holdToDelete(onDelete, onClick = onClick).padding(vertical = 10.dp)) {
        Text(time, Modifier.width(68.dp), style = MaterialTheme.typography.bodyLarge, color = if (isNow) color else if (color == Palette.Done) color else Palette.Muted)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = if (color == Palette.Done) color else Palette.Muted)
        }
        if (isNow) StarMark(Palette.Text, Modifier.padding(top = 5.dp, end = 4.dp), size = 12.dp)
    }
}

// ---------- Week view: the timeline ----------

/** Day names and dates above the week's columns. Today is brightest; tap a day to open it. */
@Composable
private fun WeekHeader(days: List<LocalDate>, today: LocalDate, onDayClick: (LocalDate) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.padding(start = Gutter, bottom = 4.dp)) {
        days.forEach { day ->
            val isToday = day == today
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onDayClick(day) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    day.dayOfWeek.shortName(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) colors.primary else colors.onSurfaceVariant,
                )
                Box(
                    Modifier.size(28.dp).clip(CircleShape).then(if (isToday) Modifier.background(colors.primary) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        day.day.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isToday) FontWeight.Bold else null,
                        color = if (isToday) colors.onPrimary else colors.onBackground,
                    )
                }
            }
        }
    }
}

/** Each day's all-day events, in line with the timeline's columns. Tap one to edit it. */
@Composable
private fun AllDayStrip(days: List<ScheduleDay>, onEventClick: (CalendarEvent) -> Unit, modifier: Modifier) {
    val compact = days.size > 1
    Row(modifier.padding(start = Gutter, bottom = 6.dp)) {
        days.forEach { day ->
            Column(Modifier.weight(1f).padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                day.allDayEvents.take(2).forEach { event ->
                    Text(
                        event.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .dashedOutline(RoundedCornerShape(6.dp))
                            .clickable { onEventClick(event) }
                            .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 3.dp),
                    )
                }
                val more = day.allDayEvents.size - 2
                if (more > 0) {
                    Text("+$more", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Midnight to midnight, drawn to scale (a block's height is its length), with one column
 * per day. Everything is placed with offsets inside
 * one tall box that scrolls.
 */
@Composable
private fun TimelineGrid(
    columns: List<ScheduleDay>,
    today: LocalDate,
    now: LocalTime,
    scroll: ScrollState,
    onBlockClick: (ScheduleBlock, LocalDate) -> Unit,
    onEventClick: (CalendarEvent) -> Unit,
    onEmptyTap: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // Blocks and timed events share one layout, so overlapping ones sit side by side
    val placed = remember(columns) { columns.map { layoutEntries(it.entries) } }
    // pointerInput below is set up once per day; this makes it always call the latest onEmptyTap.
    val latestOnEmptyTap by rememberUpdatedState(onEmptyTap)

    Box(modifier.verticalScroll(scroll).padding(top = 10.dp, bottom = LocalBottomSpace.current)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(HourHeight * 24)) {
            val columnWidth = (maxWidth - Gutter) / columns.size
            val compact = columns.size > 1

            // Hour lines and labels
            for (hour in 0 until 24) {
                val y = HourHeight * hour
                Text(
                    hourLabel(hour),
                    modifier = Modifier.offset(y = y - 7.dp).width(Gutter - 10.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                Box(Modifier.offset(x = Gutter, y = y).width(maxWidth - Gutter).height(1.dp).background(Color.White.copy(alpha = 0.05f)))
            }

            columns.forEachIndexed { index, column ->
                val day = column.date
                val x = Gutter + columnWidth * index

                // Thin line between days
                if (index > 0) {
                    Box(Modifier.offset(x = x).width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.05f)))
                }

                // Empty space: tap to add a block on this day at that time (snapped to the half hour)
                Box(
                    Modifier
                        .offset(x = x)
                        .width(columnWidth)
                        .fillMaxHeight()
                        .pointerInput(day) {
                            detectTapGestures { pos -> latestOnEmptyTap(day, timeAtOffset(pos.y, HourHeight.toPx())) }
                        }
                )

                // Blocks and events (drawn after the tap area, so tapping one opens it instead)
                val nowHere = now.takeIf { day == today }
                placed[index].forEach { p ->
                    val entry = p.item
                    val isNow = nowHere != null && nowHere >= entry.start && nowHere < entry.end
                    val isPast = day < today || (nowHere != null && entry.end <= nowHere)
                    when (entry) {
                        is TimelineEntry.Block -> BlockBox(
                            block = entry.block,
                            lane = p.lane,
                            laneCount = p.laneCount,
                            columnX = x,
                            columnWidth = columnWidth,
                            compact = compact,
                            isNow = isNow,
                            isPast = isPast,
                            onClick = { onBlockClick(entry.block, day) },
                        )
                        is TimelineEntry.Event -> EventBox(
                            entry = entry,
                            lane = p.lane,
                            laneCount = p.laneCount,
                            columnX = x,
                            columnWidth = columnWidth,
                            compact = compact,
                            isPast = isPast,
                            onClick = { onEventClick(entry.event) },
                        )
                    }
                }

                // The "now" line, only across today's column
                if (nowHere != null) {
                    val y = HourHeight * (minuteOfDay(nowHere) / 60f)
                    Box(
                        Modifier.offset(x = x - 5.dp, y = y - 5.dp).size(10.dp)
                            .clip(CircleShape).background(colors.primary)
                    )
                    Box(Modifier.offset(x = x, y = y - 1.dp).width(columnWidth).height(2.dp).background(colors.primary))
                }
            }
        }
    }
}

@Composable
private fun BlockBox(
    block: ScheduleBlock,
    lane: Int,
    laneCount: Int,
    columnX: Dp,
    columnWidth: Dp,
    compact: Boolean,
    isNow: Boolean,
    isPast: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)

    val top = HourHeight * (minuteOfDay(block.start) / 60f)
    val height = (HourHeight * (minutesBetween(block.start, block.end) / 60f)).coerceAtLeast(MinBlockHeight)
    val laneWidth = columnWidth / laneCount

    Row(
        Modifier
            .offset(x = columnX + laneWidth * lane + 1.dp, y = top + 1.dp)
            .width(laneWidth - 2.dp)
            .height(height - 2.dp)
            .alpha(if (isPast) 0.55f else 1f) // finished blocks fade back
            .clip(shape)
            .background(Color.White.copy(alpha = if (isNow) 0.18f else 0.08f))
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 3.dp)) {
            Text(
                block.title,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Only show details when the block is tall enough to fit them.
            // Week view's narrow columns just get the start time.
            if (height >= 44.dp) {
                Text(
                    if (compact) hhmm(block.start) else buildString {
                        append("${hhmm(block.start)}–${hhmm(block.end)}")
                        if (block.repeats) append(" · ${repeatLabel(block.days)}")
                        if (isNow) append(" · Now")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNow) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A calendar event on the timeline: no fill, just a dashed outline, so it reads as
 * "something happening" rather than one of your own blocks.
 */
@Composable
private fun EventBox(
    entry: TimelineEntry.Event,
    lane: Int,
    laneCount: Int,
    columnX: Dp,
    columnWidth: Dp,
    compact: Boolean,
    isPast: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val top = HourHeight * (minuteOfDay(entry.start) / 60f)
    val height = (HourHeight * (minutesBetween(entry.start, entry.end) / 60f)).coerceAtLeast(MinBlockHeight)
    val laneWidth = columnWidth / laneCount

    Column(
        Modifier
            .offset(x = columnX + laneWidth * lane + 1.dp, y = top + 1.dp)
            .width(laneWidth - 2.dp)
            .height(height - 2.dp)
            .alpha(if (isPast) 0.55f else 1f)
            .clip(shape)
            .dashedOutline(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!compact) {
                Icon(PolarisIcons.Calendar, contentDescription = "Event", tint = colors.primary, modifier = Modifier.size(14.dp).padding(end = 4.dp))
            }
            Text(
                entry.event.title,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (height >= 44.dp) {
            Text(
                if (compact) hhmm(entry.start) else "${hhmm(entry.start)}–${hhmm(entry.end)} · Event",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A dashed outline (Modifier.border can't do dashes, so it's drawn by hand). */
@Composable
private fun Modifier.dashedOutline(shape: RoundedCornerShape): Modifier {
    // Read the colour here; drawBehind runs while drawing, outside composition.
    val color = Palette.Muted
    return drawBehind {
    val stroke = 1.5.dp.toPx()
    val radius = shape.topStart.toPx(size, this)
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
    }
}

// ---------- Add / edit dialog ----------

/** Reminder options for a block: minutes before it starts (null = off). */
private val ReminderChoices = listOf(
    null to "Off",
    0 to "At start",
    5 to "5 min before",
    10 to "10 min",
    15 to "15 min",
    30 to "30 min",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockDialog(
    existing: ScheduleBlock?,
    initialStart: LocalTime,
    initialDays: Set<DayOfWeek>,
    viewedDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (title: String, start: LocalTime, end: LocalTime, days: Set<DayOfWeek>, remindMinutesBefore: Int?) -> Unit,
    onDelete: ((SeriesScope) -> Unit)?,
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var start by remember { mutableStateOf(existing?.start ?: initialStart) }
    var end by remember { mutableStateOf(existing?.end ?: initialStart.oneHourLater()) }
    var days by remember { mutableStateOf(existing?.let { daysFromBits(it.days) } ?: initialDays) }
    var remind by remember { mutableStateOf(if (existing != null) existing.remindMinutesBefore else 0) }
    val valid = title.isNotBlank() && end > start

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New block" else "Edit block") },
        text = {
            // Scrolls: with all its options this is taller than a small phone
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("e.g. Gym, Deep work, Class") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeButton("Start", start, onPick = {
                        start = it
                        if (end <= it) end = it.oneHourLater()
                    })
                    TimeButton("End", end, onPick = { end = it })
                }

                Text("Repeat", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = days.isEmpty(), onClick = { days = emptySet() }, label = { Text("Once") })
                    FilterChip(selected = days == AllDays, onClick = { days = AllDays }, label = { Text("Every day") })
                    FilterChip(selected = days == Weekdays, onClick = { days = Weekdays }, label = { Text("Weekdays") })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekOrder.forEach { day ->
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = { Text(day.shortName().take(2)) },
                        )
                    }
                }

                Text("Reminder", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReminderChoices.forEach { (minutes, label) ->
                        FilterChip(selected = remind == minutes, onClick = { remind = minutes }, label = { Text(label) })
                    }
                }

                val hint = when {
                    end <= start -> "End must be after start."
                    days.isEmpty() -> "Only on ${shortDate(existing?.date ?: viewedDate)}."
                    else -> "Repeats ${repeatLabel(days.toBits()).lowercase()}."
                }
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (end <= start) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // A repeating block can go for one day, from here on, or entirely
                if (existing != null && existing.repeats && onDelete != null) {
                    Text("Hold to delete", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HoldToDeleteButton({ onDelete(SeriesScope.ThisDay) }, text = shortDate(viewedDate))
                        HoldToDeleteButton({ onDelete(SeriesScope.Following) }, text = "${shortDate(viewedDate)} and after")
                        HoldToDeleteButton({ onDelete(SeriesScope.All) }, text = "All days")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, start, end, days, remind) }, enabled = valid) { Text("Save") }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null && existing?.repeats != true) {
                    HoldToDeleteButton({ onDelete(SeriesScope.All) })
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
