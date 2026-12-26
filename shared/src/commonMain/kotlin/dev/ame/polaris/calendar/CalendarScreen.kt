package dev.ame.polaris.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import dev.ame.polaris.Palette
import dev.ame.polaris.ui.AddButton
import dev.ame.polaris.ui.LocalBottomSpace
import dev.ame.polaris.ui.StarCheck
import dev.ame.polaris.ui.StarMark
import dev.ame.polaris.ui.holdToDelete
import dev.ame.polaris.ui.softSelection
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ame.polaris.tasks.Task
import dev.ame.polaris.tasks.TaskDao
import dev.ame.polaris.ui.DateArrows
import dev.ame.polaris.ui.LocalUndo
import dev.ame.polaris.ui.PageHeader
import dev.ame.polaris.ui.PagePadding
import dev.ame.polaris.util.hhmm
import dev.ame.polaris.util.longDate
import dev.ame.polaris.util.shortDate
import kotlinx.datetime.LocalDate
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight

@Composable
fun CalendarScreen(
    eventDao: EventDao,
    taskDao: TaskDao,
    modifier: Modifier = Modifier,
    vm: CalendarViewModel = viewModel { CalendarViewModel(eventDao, taskDao) },
) {
    val state by vm.state.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CalendarEvent?>(null) }
    val undo = LocalUndo.current

    BoxWithConstraints(modifier.fillMaxSize().padding(start = PagePadding, end = PagePadding, top = PagePadding)) {
        val wide = maxWidth >= 720.dp
        val month: @Composable (Modifier) -> Unit = { m ->
            MonthView(
                state = state,
                onPrevious = vm::previousMonth,
                onNext = vm::nextMonth,
                onToday = vm::goToToday,
                onSelect = vm::select,
                cellHeight = if (wide) 64.dp else 46.dp,
                modifier = m,
            )
        }
        val day: @Composable (Modifier) -> Unit = { m ->
            DayPanel(
                state = state,
                onAdd = { adding = true },
                onEditEvent = { editing = it },
                onDeleteEvent = { event ->
                    vm.deleteEvent(event.id)
                    undo.offer("Event deleted") { vm.restoreEvent(event) }
                },
                onToggleTask = vm::toggleTask,
                modifier = m,
            )
        }

        if (wide) {
            // Wide: the month on the left, the selected day on the right
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                month(Modifier.weight(1f).widthIn(max = 640.dp).verticalScroll(rememberScrollState()))
                day(Modifier.width(300.dp).padding(top = 12.dp))
            }
        } else {
            // Narrow: month on top, the selected day below
            Column(Modifier.fillMaxSize()) {
                month(Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                day(Modifier.weight(1f))
            }
        }
    }

    if (adding || editing != null) {
        val existing = editing
        EventDialog(
            existing = existing,
            date = state.selected,
            onDismiss = { adding = false; editing = null },
            onSave = { title, date, start, end, endDate ->
                vm.saveEvent(existing, title, date, start, end, endDate)
                adding = false
                editing = null
            },
            onDelete = existing?.let { event ->
                {
                    editing = null
                    vm.deleteEvent(event.id)
                    undo.offer("Event deleted") { vm.restoreEvent(event) }
                }
            },
        )
    }
}

// ---------- Month grid ----------

@Composable
private fun MonthView(
    state: CalendarUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    cellHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        PageHeader("Calendar", subtitle = monthTitle(state.month)) {
            DateArrows(onToday = onToday, onPrevious = onPrevious, onNext = onNext)
        }
        Spacer(Modifier.height(16.dp))

        Row {
            WeekdayLabels.forEach {
                Text(
                    it,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        // 42 days -> 6 rows of 7
        state.days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().height(cellHeight)) {
                week.forEach { date ->
                    DayCell(
                        date = date,
                        inMonth = date.month == state.month.month,
                        isToday = date == state.today,
                        isPast = date < state.today,
                        isSelected = date == state.selected,
                        // A star if anything is on: an event, or a task still to do
                        hasStar = state.events[date].orEmpty().isNotEmpty() || state.tasks[date].orEmpty().any { !it.done },
                        onClick = { onSelect(date) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/** One day in the month: its number, and a small star under it if something's on. Today is the brightest. */
@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isPast: Boolean,
    isSelected: Boolean,
    hasStar: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = when {
        isToday || isSelected -> Palette.Text
        !inMonth -> Palette.FaintStar
        isPast -> Palette.Muted
        else -> Palette.Soft
    }
    Column(
        modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(14.dp))
            .softSelection(isSelected)
            .clickable(onClickLabel = if (hasStar) "Show what's on" else null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            date.day.toString(),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isToday) FontWeight.Bold else null,
            color = color,
        )
        // The space is always there, so numbers line up with or without a star
        Box(Modifier.size(9.dp)) {
            if (hasStar) StarMark(if (inMonth && !isPast) Palette.Text else Palette.Muted, size = 9.dp)
        }
    }
}


// ---------- Selected day ----------

@Composable
private fun DayPanel(
    state: CalendarUiState,
    onAdd: () -> Unit,
    onDeleteEvent: (CalendarEvent) -> Unit,
    onEditEvent: (CalendarEvent) -> Unit,
    onToggleTask: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                longDate(state.selected),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            AddButton("Add event", onClick = onAdd)
        }

        if (state.selectedEvents.isEmpty() && state.selectedTasks.isEmpty()) {
            Text(
                "Nothing on.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = LocalBottomSpace.current)) {
            // Prefixed keys: an event and a task can never be confused for each other.
            items(state.selectedEvents, key = { "e-${it.id}" }) { event ->
                EventRow(event, onClick = { onEditEvent(event) }, onDelete = { onDeleteEvent(event) }, Modifier.animateItem())
            }
            items(state.selectedTasks, key = { "t-${it.id}" }) { task ->
                DueTaskRow(task, onToggle = { onToggleTask(task.id) }, Modifier.animateItem())
            }
        }
    }
}

/** Tap to edit, hold to delete. */
@Composable
private fun EventRow(event: CalendarEvent, onClick: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().holdToDelete(onDelete, onClick = onClick).padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(event.title, style = MaterialTheme.typography.bodyLarge, color = Palette.Text)
            // Two dates don't fit next to the title
            if (event.isMultiDay) Text(timeLabel(event), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        if (!event.isMultiDay) Text(timeLabel(event), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
    }
}

/** A task due this day. Ticking it here is the same as ticking it on the Tasks page. */
@Composable
private fun DueTaskRow(task: Task, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val color = if (task.done) Palette.Done else Palette.Soft
    Row(modifier.fillMaxWidth().offset(x = (-13).dp), verticalAlignment = Alignment.CenterVertically) {
        StarCheck(task.done, onToggle, label = task.title, color = color)
        Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

private fun timeLabel(event: CalendarEvent): String {
    if (event.isMultiDay) {
        // "9–11 Nov", or with times "9 Nov 14:00 → 11 Nov 10:00"
        val from = shortDate(event.date) + (event.start?.let { " ${hhmm(it)}" } ?: "")
        val to = shortDate(event.lastDate) + (event.end?.let { " ${hhmm(it)}" } ?: "")
        return "$from → $to"
    }
    val start = event.start ?: return "All day"
    val end = event.end ?: return hhmm(start)
    return "${hhmm(start)}–${hhmm(end)}"
}
