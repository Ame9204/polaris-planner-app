package dev.ame.polaris.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.TextField
import dev.ame.polaris.Palette
import dev.ame.polaris.ui.AddButton
import dev.ame.polaris.ui.BrightButton
import dev.ame.polaris.ui.LocalBottomSpace
import dev.ame.polaris.ui.StarCheck
import dev.ame.polaris.ui.holdToDelete
import dev.ame.polaris.ui.layoutOutset
import dev.ame.polaris.ui.plainFieldColors
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ame.polaris.ui.EmptyState
import dev.ame.polaris.ui.LocalUndo
import dev.ame.polaris.ui.PageHeader
import dev.ame.polaris.ui.PagePadding
import dev.ame.polaris.ui.PolarisIcons
import dev.ame.polaris.ui.ReadableWidth
import dev.ame.polaris.ui.DateButton
import dev.ame.polaris.ui.TimeButton
import dev.ame.polaris.ui.currentTime
import dev.ame.polaris.util.hhmm
import dev.ame.polaris.util.shortDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** How many finished tasks show before "Show more". */
const val DoneShown = 3

/** Finished tasks, the ones finished last first. (changedAt is when a task was last touched, normally ticking it.) */
fun latestDone(tasks: List<Task>): List<Task> = tasks.filter { it.done }.sortedByDescending { it.changedAt }

@Composable
fun TasksScreen(
    dao: TaskDao,
    modifier: Modifier = Modifier,
    // viewModel { } creates it once and keeps it while the app runs.
    vm: TasksViewModel = viewModel { TasksViewModel(dao) },
) {
    // collectAsState turns the StateFlow into Compose state: when the list changes, this redraws.
    val tasks by vm.tasks.collectAsState()
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    val undo = LocalUndo.current

    // Undone first, sorted by due date (no date last); done tasks after.
    val todo = tasks.filter { !it.done }.sortedWith(compareBy(nullsLast()) { it.due })
    val done = latestDone(tasks)
    var showAllDone by rememberSaveable { mutableStateOf(false) }

    // The task whose "Remind me" dialog is open, if any
    var remindingTask by remember { mutableStateOf<Task?>(null) }

    fun delete(task: Task) {
        vm.delete(task.id)
        undo.offer("Task deleted") { vm.restore(task) }
    }

    Column(modifier.fillMaxSize().padding(start = PagePadding, end = PagePadding, top = PagePadding).widthIn(max = ReadableWidth)) {
        PageHeader(
            "Tasks",
            subtitle = when {
                tasks.isEmpty() -> null
                todo.isEmpty() -> "All done"
                else -> "${todo.size} to do"
            },
        )
        Spacer(Modifier.height(16.dp))

        AddTaskRow(onAdd = vm::add)

        if (tasks.isEmpty()) {
            EmptyState(
                "No tasks yet",
                "Add one above. Give it a due date to see it on the Calendar.",
            )
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = LocalBottomSpace.current)) {
            // animateItem(): rows slide into place when the list changes, instead of jumping.
            items(todo, key = { it.id }) { task ->
                TaskRow(
                    task, today,
                    onToggle = { vm.toggleDone(task.id) },
                    onReminder = { remindingTask = task },
                    onDelete = { delete(task) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    Text(
                        "Done",
                        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp).animateItem(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(if (showAllDone) done else done.take(DoneShown), key = { it.id }) { task ->
                    TaskRow(
                        task, today,
                        onToggle = { vm.toggleDone(task.id) },
                        onReminder = { remindingTask = task },
                        onDelete = { delete(task) },
                        modifier = Modifier.animateItem(),
                    )
                }
                if (done.size > DoneShown) {
                    item(key = "done-more") {
                        TextButton(
                            onClick = { showAllDone = !showAllDone },
                            // Text buttons pad their text by 12 dp; this lines it up with the list
                            modifier = Modifier.offset(x = (-12).dp).animateItem(),
                        ) {
                            Text(if (showAllDone) "Show less" else "Show ${done.size - DoneShown} more", color = Palette.Soft)
                        }
                    }
                }
            }
        }
    }

    remindingTask?.let { task ->
        ReminderDialog(
            task = task,
            today = today,
            onDismiss = { remindingTask = null },
            onSave = { at ->
                vm.setReminder(task.id, at)
                remindingTask = null
            },
        )
    }
}

/**
 * "Remind me" for one task: a date and a time. Opens on the task's current reminder,
 * or a sensible guess (its due date, or today, at the next hour / 09:00).
 */
@Composable
private fun ReminderDialog(task: Task, today: LocalDate, onDismiss: () -> Unit, onSave: (LocalDateTime?) -> Unit) {
    val guess = remember(task) {
        task.remindAt ?: run {
            val day = task.due?.takeIf { it >= today } ?: today
            val time = if (day == today) LocalTime(minOf(currentTime().hour + 1, 23), 0) else LocalTime(9, 0)
            day.atTime(time)
        }
    }
    var date by remember { mutableStateOf(guess.date) }
    var time by remember { mutableStateOf(guess.time) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(PolarisIcons.Bell, contentDescription = null) },
        title = { Text("Remind me") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(task.title, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateButton("Date", date, onPick = { date = it })
                    TimeButton("Time", time, onPick = { time = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(date.atTime(time)) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (task.remindAt != null) {
                    TextButton(onClick = { onSave(null) }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** "New task" to type into. The due date and + only appear once you've started typing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTaskRow(onAdd: (String, LocalDate?) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var due by remember { mutableStateOf<LocalDate?>(null) }
    var pickingDate by remember { mutableStateOf(false) }

    fun submit() {
        onAdd(title, due)
        title = ""
        due = null
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        TextField(
            value = title,
            onValueChange = { title = it },
            placeholder = { Text("New task") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            colors = plainFieldColors(),
            // Text fields pad their text by 16 dp; this lines it up with the title above
            modifier = Modifier.weight(1f).offset(x = (-16).dp),
        )
        if (title.isNotBlank()) {
            BrightButton(onClick = { pickingDate = true }) { Text(due?.let(::shortDate) ?: "Due") }
            AddButton("Add task", onClick = ::submit)
        }
    }

    if (pickingDate) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    // The picker gives milliseconds at midnight UTC; convert to a plain date.
                    due = state.selectedDateMillis?.let {
                        Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { due = null; pickingDate = false }) { Text("No date") }
            },
        ) {
            DatePicker(state)
        }
    }
}

/**
 * A ring, the task, and when it's due. Tap the ring to finish it, tap the task to set a
 * reminder, hold it to delete. The sooner it's due, the brighter it is.
 */
@Composable
private fun TaskRow(
    task: Task,
    today: LocalDate,
    onToggle: () -> Unit,
    onReminder: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val due = task.due
    val color = when {
        task.done -> Palette.Done
        due == null -> Palette.Muted
        due.toEpochDays() - today.toEpochDays() <= 1 -> Palette.Text // overdue, today or tomorrow
        else -> Palette.Soft
    }
    // Reaches 13 dp past the text on each side, so the ring (not its touch area) lines up with the title
    Row(
        modifier.fillMaxWidth().layoutOutset(13.dp).holdToDelete(onDelete, onClick = onReminder).padding(end = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarCheck(task.done, onToggle, label = task.title, color = color)
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(task.title, style = MaterialTheme.typography.bodyLarge, color = color)
            task.remindAt?.let { at ->
                Text("Reminder ${shortDate(at.date)}, ${hhmm(at.time)}", style = MaterialTheme.typography.bodySmall, color = if (task.done) Palette.Done else Palette.Muted)
            }
        }
        val label = if (task.done) "Done" else due?.let { dueLabel(it, today) }
        if (label != null) {
            Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium, color = color)
        }
    }
}

private fun dueLabel(due: LocalDate, today: LocalDate): String = when {
    due == today -> "Today"
    due < today -> "Overdue · ${shortDate(due)}"
    due.toEpochDays() - today.toEpochDays() == 1L -> "Tomorrow"
    else -> shortDate(due)
}
