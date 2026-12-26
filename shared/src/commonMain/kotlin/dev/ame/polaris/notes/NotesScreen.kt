package dev.ame.polaris.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import dev.ame.polaris.Palette
import dev.ame.polaris.ui.AddButton
import dev.ame.polaris.ui.HoldToDeleteIcon
import dev.ame.polaris.ui.LocalBottomSpace
import dev.ame.polaris.ui.holdToDelete
import dev.ame.polaris.ui.layoutOutset
import dev.ame.polaris.ui.plainFieldColors
import dev.ame.polaris.ui.softSelection
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ame.polaris.ui.EmptyState
import dev.ame.polaris.ui.LocalUndo
import dev.ame.polaris.ui.PageHeader
import dev.ame.polaris.ui.PagePadding
import dev.ame.polaris.ui.PolarisIcons
import dev.ame.polaris.ui.QuietIconButton
import dev.ame.polaris.ui.ReadableWidth
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.ame.polaris.util.today
import kotlinx.datetime.LocalDate

@Composable
fun NotesScreen(
    dao: NoteDao,
    folderDao: NoteFolderDao,
    modifier: Modifier = Modifier,
    vm: NotesViewModel = viewModel { NotesViewModel(dao, folderDao) },
) {
    val state by vm.state.collectAsState()
    val today = remember { today() }
    val selected = state.selected

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp

        // The Back gesture goes from a folder to the main list. (This comes first: the handler
        // below is newer, so with a note open on a phone, that one wins.)
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = state.openFolder != null,
            onBackCompleted = { vm.openFolder(null) },
        )

        // On a phone with a note open, the Back gesture closes the note instead of leaving the app.
        // (Always called; `isBackEnabled` switches it on and off.)
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = !wide && selected != null,
            onBackCompleted = vm::close,
        )

        if (wide) {
            // Wide: list on the left, the open note on the right
            Row(Modifier.fillMaxSize()) {
                NotesList(state, today, vm, Modifier.width(320.dp).fillMaxHeight())
                if (selected != null) {
                    NoteEditor(selected, state.folders, vm, onBack = null, modifier = Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Text("Select a note, or make a new one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (selected != null) {
            // Narrow, note open: the editor takes the whole screen.
            NoteEditor(selected, state.folders, vm, onBack = vm::close, modifier = Modifier.fillMaxSize())
        } else {
            NotesList(state, today, vm, Modifier.fillMaxSize())
        }
    }
}

// ---------- List ----------

@Composable
private fun NotesList(state: NotesUiState, today: LocalDate, vm: NotesViewModel, modifier: Modifier) {
    val undo = LocalUndo.current
    val folder = state.openFolder
    val searching = state.query.isNotBlank()
    var naming by remember { mutableStateOf<FolderNaming?>(null) }

    Column(modifier.padding(start = PagePadding, end = PagePadding, top = PagePadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (folder != null) {
                // Icon buttons pad their icon by 12 dp; this lines it up with the text below
                IconButton(onClick = { vm.openFolder(null) }, Modifier.padding(top = 12.dp).offset(x = (-12).dp)) {
                    Icon(PolarisIcons.Back, contentDescription = "Back to all notes")
                }
            }
            PageHeader(folder?.name ?: "Notes", subtitle = (if (folder == null) state.notes else state.shown).size.takeIf { it > 0 }?.let(::noteCount)) {
                if (folder == null) {
                    QuietIconButton(PolarisIcons.NewFolder, "New folder", onClick = { naming = FolderNaming.New })
                } else {
                    QuietIconButton(PolarisIcons.Edit, "Rename folder", onClick = { naming = FolderNaming.Rename(folder) })
                }
                AddButton("New note", onClick = vm::create)
            }
        }
        Spacer(Modifier.height(16.dp))
        TextField(
            value = state.query,
            onValueChange = vm::setQuery,
            placeholder = { Text(if (folder == null) "Search" else "Search all notes") },
            trailingIcon = if (state.query.isNotEmpty()) {
                { QuietIconButton(PolarisIcons.Close, "Clear search", onClick = { vm.setQuery("") }) }
            } else null,
            singleLine = true,
            colors = plainFieldColors(),
            // Text fields pad their text by 16 dp; this lines it up with the title above
            modifier = Modifier.fillMaxWidth().offset(x = (-16).dp),
        )

        if (state.shown.isEmpty() && (searching || folder != null || state.folders.isEmpty())) {
            if (folder != null && !searching) {
                EmptyState("Nothing in here yet", "Tap + to write a note here, or open another note and tap its folder button.")
            } else if (!searching) {
                EmptyState("No notes yet", "Tap + to write one. It can hold checkboxes, lists, tables, headings and code.")
            } else {
                EmptyState("Nothing found", "No notes contain \"${state.query.trim()}\".")
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = LocalBottomSpace.current)) {
            if (folder == null && !searching) {
                items(state.folders, key = { "folder-${it.id}" }) { item ->
                    FolderRow(
                        item,
                        count = state.notes.count { it.folderId == item.id },
                        onClick = { vm.openFolder(item.id) },
                        onDelete = {
                            vm.deleteFolder(item.id)
                            undo.offer("Folder deleted, its notes are kept") { vm.restoreFolder(item) }
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            items(state.shown, key = { it.id }) { note ->
                NoteRow(
                    note = note,
                    folderName = if (searching) state.folderOf(note)?.name else null,
                    today = today,
                    isSelected = note.id == state.selectedId,
                    onClick = { vm.select(note.id) },
                    onDelete = {
                        vm.delete(note.id)
                        undo.offer("Note deleted") { vm.restore(note) }
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    naming?.let { what ->
        FolderNameDialog(
            what,
            onDismiss = { naming = null },
            onSave = { name ->
                if (what is FolderNaming.Rename) vm.renameFolder(what.folder, name) else vm.createFolder(name)
                naming = null
            },
        )
    }
}

private fun noteCount(count: Int) = if (count == 1) "1 note" else "$count notes"

/** Tap to open, hold to delete. */
@Composable
private fun FolderRow(folder: NoteFolder, count: Int, onClick: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().layoutOutset(12.dp).holdToDelete(onDelete, onClick = onClick).padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PolarisIcons.Folder, contentDescription = "Folder", tint = Palette.Soft, modifier = Modifier.padding(end = 12.dp).size(20.dp))
        Text(
            folder.name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("$count", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

/** What a folder name is being typed for. */
private sealed interface FolderNaming {
    data object New : FolderNaming
    data class Rename(val folder: NoteFolder) : FolderNaming
}

@Composable
private fun FolderNameDialog(what: FolderNaming, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val old = (what as? FolderNaming.Rename)?.folder?.name.orEmpty()
    var name by remember { mutableStateOf(TextFieldValue(old, TextRange(0, old.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun save() {
        if (name.text.isNotBlank()) onSave(name.text)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (what is FolderNaming.Rename) "Rename folder" else "New folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = ::save, enabled = name.text.isNotBlank()) { Text(if (what is FolderNaming.Rename) "Save" else "Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Picks the folder for a note. */
@Composable
private fun MoveDialog(folders: List<NoteFolder>, current: String?, onDismiss: () -> Unit, onNewFolder: () -> Unit, onMove: (String?) -> Unit) {
    // A folder that's gone counts as none
    val inFolder = current?.takeIf { id -> folders.any { it.id == id } }
    @Composable
    fun Choice(name: String, id: String?) = Row(
        Modifier.fillMaxWidth().softSelection(id == inFolder).clip(RoundedCornerShape(14.dp))
            .selectable(selected = id == inFolder, role = Role.RadioButton) { onMove(id) }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (id != null) Icon(PolarisIcons.Folder, contentDescription = null, tint = Palette.Soft, modifier = Modifier.padding(end = 12.dp).size(20.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to folder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Choice("No folder", null)
                folders.forEach { Choice(it.name, it.id) }
            }
        },
        confirmButton = { TextButton(onClick = onNewFolder) { Text("New folder") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Tap to open, hold to delete. [folderName] shows in search results. */
@Composable
private fun NoteRow(note: Note, folderName: String?, today: LocalDate, isSelected: Boolean, onClick: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    // Wider than the text by 12 dp on each side, so the text still lines up with the title
    Box(modifier.fillMaxWidth().layoutOutset(12.dp).softSelection(isSelected).holdToDelete(onDelete, onClick = onClick)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note.pinned) {
                    Icon(PolarisIcons.Pin, contentDescription = "Pinned", tint = Palette.Text, modifier = Modifier.padding(end = 6.dp).size(14.dp))
                }
                Text(
                    displayTitle(note),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (note.pinned || isSelected) Palette.Text else Palette.Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    updatedLabel(note.updatedAt, today),
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            // Only show a second line when the title isn't already the first line of text
            val preview = remember(note.body) { previewText(note.body) }.takeIf { note.title.isNotBlank() && it.isNotEmpty() }
            val ticked = remember(note.body) { checkProgress(note.body) }?.let { "$it done" }
            val details = listOfNotNull(folderName, ticked, preview).joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---------- Editor ----------

@Composable
private fun NoteEditor(note: Note, folders: List<NoteFolder>, vm: NotesViewModel, onBack: (() -> Unit)?, modifier: Modifier) {
    // key(note.id): switching notes throws away this note's local text state and starts fresh.
    // Inside, the text lives here while you type; the database only gets autosaved copies,
    // so saves never move your cursor.
    key(note.id) {
        val colors = MaterialTheme.colorScheme
        var title by remember { mutableStateOf(note.title) }
        var body by remember { mutableStateOf(note.body) }
        val doc = remember {
            NoteDocument(note.body) {
                body = it
                vm.edit(note.id, title, it)
            }
        }
        // The whole note as Markdown text, for selecting or copying across lines. Null = normal editing.
        var source by remember { mutableStateOf<String?>(null) }
        val undo = LocalUndo.current
        var moving by remember { mutableStateOf(false) }
        var newFolder by remember { mutableStateOf(false) }

        // A new note is ready to type in
        LaunchedEffect(doc) { if (note.isBlank) doc.writeAtEnd() }

        Box(modifier.fillMaxHeight().widthIn(max = ReadableWidth)) {
            Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(PolarisIcons.Back, contentDescription = "Back to notes") }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        source = if (source == null) body else null
                    }) {
                        Text(if (source == null) "Markdown" else "Done", color = if (source == null) Palette.Muted else Palette.Text)
                    }
                    IconButton(onClick = { moving = true }) {
                        Icon(
                            PolarisIcons.Folder,
                            contentDescription = "Move to folder",
                            tint = if (folders.any { it.id == note.folderId }) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { vm.togglePinned(note.id) }) {
                        Icon(
                            PolarisIcons.Pin,
                            contentDescription = if (note.pinned) "Unpin" else "Pin",
                            tint = if (note.pinned) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    HoldToDeleteIcon("Hold to delete note", onDelete = {
                        // Keep what's typed so far, so Undo brings back the latest text.
                        val deleted = note.copy(title = title, body = body)
                        vm.delete(note.id)
                        undo.offer("Note deleted") { vm.restore(deleted) }
                    })
                }

                TextField(
                    value = title,
                    onValueChange = {
                        title = it
                        vm.edit(note.id, title, body)
                    },
                    placeholder = { Text("Title", style = MaterialTheme.typography.headlineSmall) },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { doc.writeAtStart() }),
                    colors = plainFieldColors(),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) doc.stopEditing() },
                )

                val markdown = source
                if (markdown == null) {
                    NoteBlocks(doc, LocalBottomSpace.current + 60.dp, Modifier.weight(1f))
                } else {
                    TextField(
                        value = markdown,
                        onValueChange = {
                            source = it
                            doc.replaceAll(it)
                        },
                        colors = plainFieldColors(),
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = LocalBottomSpace.current),
                    )
                }
            }

            if (source == null) {
                // Just above the keyboard, or above the navigation when there's no keyboard on screen
                val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                NoteToolbar(
                    doc,
                    Modifier.align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = if (keyboard) 8.dp else LocalBottomSpace.current),
                )
            }
        }

        if (moving) {
            MoveDialog(
                folders,
                current = note.folderId,
                onDismiss = { moving = false },
                onNewFolder = { moving = false; newFolder = true },
                onMove = { vm.moveNote(note.id, it); moving = false },
            )
        }
        if (newFolder) {
            FolderNameDialog(
                FolderNaming.New,
                onDismiss = { newFolder = false },
                onSave = { vm.createFolder(it, moving = note.id); newFolder = false },
            )
        }
    }
}
