package dev.ame.polaris.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ame.polaris.util.newId
import dev.ame.polaris.util.nowMillis
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NotesUiState(
    val query: String = "",
    val notes: List<Note> = emptyList(),
    val selectedId: String? = null,
    val folders: List<NoteFolder> = emptyList(),
    val openFolderId: String? = null,
) {
    val selected: Note? get() = notes.firstOrNull { it.id == selectedId }

    /** The folder being looked at, or null for the main list. */
    val openFolder: NoteFolder? get() = folders.firstOrNull { it.id == openFolderId }

    fun folderOf(note: Note): NoteFolder? = folders.firstOrNull { it.id == note.folderId }

    /** What the list shows. A search looks through every folder. */
    val shown: List<Note>
        get() = if (query.isNotBlank()) notes else notes.filter { folderOf(it) == openFolder }
}

/** How long typing has to pause before it's written to the database. */
const val SaveDelayMs = 300L

class NotesViewModel(private val dao: NoteDao, private val folderDao: NoteFolderDao) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selectedId = MutableStateFlow<String?>(null)
    private val openFolderId = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<NotesUiState> = combine(
        query.flatMapLatest { dao.observeSearch(it.trim()) },
        query,
        selectedId,
        folderDao.observeAll(),
        openFolderId,
    ) { notes, q, selected, folders, open ->
        NotesUiState(q, notes, selected, folders, open)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState())

    // ---- Autosave ----
    // Each keystroke restarts a short timer; only when typing pauses is the note saved.
    // The Mutex makes saves run one at a time, in order, so an older save can never
    // land after a newer one.
    private val pendingSaves = mutableMapOf<String, Job>()
    private val latestText = mutableMapOf<String, Pair<String, String>>()
    private val writeLock = Mutex()

    fun edit(id: String, title: String, body: String) {
        latestText[id] = title to body
        pendingSaves[id]?.cancel()
        pendingSaves[id] = viewModelScope.launch {
            delay(SaveDelayMs)
            writeLock.withLock { dao.updateContent(id, title, body, nowMillis()) }
            pendingSaves.remove(id)
        }
    }

    // ---- List actions ----

    fun setQuery(text: String) {
        query.value = text
    }

    fun create() {
        leaveCurrent()
        val now = nowMillis()
        val note = Note(id = newId(), createdAt = now, updatedAt = now, folderId = state.value.openFolder?.id)
        query.value = "" // so the new note isn't hidden by an old search
        selectedId.value = note.id
        viewModelScope.launch { writeLock.withLock { dao.upsert(note) } }
    }

    fun select(id: String) {
        if (id == selectedId.value) return
        leaveCurrent()
        selectedId.value = id
    }

    fun close() {
        leaveCurrent()
        selectedId.value = null
    }

    // ---- Folders ----

    /** Opens a folder, or goes back to the main list with null. */
    fun openFolder(id: String?) {
        openFolderId.value = id
        query.value = ""
    }

    /** Makes a folder, and puts the note [moving] in it if there is one. */
    fun createFolder(name: String, moving: String? = null) {
        val clean = name.trim().ifEmpty { return }
        val folder = NoteFolder(id = newId(), name = clean, createdAt = nowMillis())
        viewModelScope.launch {
            folderDao.upsert(folder)
            if (moving != null) writeLock.withLock { dao.setFolder(moving, folder.id) }
        }
    }

    fun renameFolder(folder: NoteFolder, name: String) {
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch { folderDao.upsert(folder.copy(name = clean)) }
    }

    /** The notes inside are kept; they move to the main list. */
    fun deleteFolder(id: String) {
        if (openFolderId.value == id) openFolderId.value = null
        viewModelScope.launch { folderDao.delete(id) }
    }

    /** Puts a deleted folder back, with its notes in it (for Undo). */
    fun restoreFolder(folder: NoteFolder) {
        viewModelScope.launch { folderDao.upsert(folder) }
    }

    /** Moves a note into a folder, or out of one with null. */
    fun moveNote(id: String, folderId: String?) {
        viewModelScope.launch { writeLock.withLock { dao.setFolder(id, folderId) } }
    }

    fun togglePinned(id: String) {
        viewModelScope.launch { writeLock.withLock { dao.togglePinned(id) } }
    }

    fun delete(id: String) {
        pendingSaves.remove(id)?.cancel()
        latestText.remove(id)
        if (selectedId.value == id) selectedId.value = null
        viewModelScope.launch { writeLock.withLock { dao.delete(id) } }
    }

    /** Puts a deleted note back (for Undo). */
    fun restore(note: Note) {
        viewModelScope.launch { writeLock.withLock { dao.upsert(note) } }
    }

    /** Leaving a note you never typed in deletes it, so "New note" then back leaves no empty notes. */
    private fun leaveCurrent() {
        val id = selectedId.value ?: return
        val (title, body) = latestText[id]
            ?: state.value.notes.firstOrNull { it.id == id }?.let { it.title to it.body }
            ?: return
        if (title.isBlank() && body.isBlank()) delete(id)
    }
}
