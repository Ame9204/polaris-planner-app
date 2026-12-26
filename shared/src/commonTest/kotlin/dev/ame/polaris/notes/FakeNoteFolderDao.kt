package dev.ame.polaris.notes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** An in-memory stand-in for the note_folders table. */
class FakeNoteFolderDao : NoteFolderDao {
    val items = MutableStateFlow<List<NoteFolder>>(emptyList())

    override fun observeAll(): Flow<List<NoteFolder>> =
        items.map { list -> list.filter { !it.deleted }.sortedBy { it.name.lowercase() } }

    override suspend fun upsertRaw(folder: NoteFolder) {
        items.update { list -> list.filterNot { it.id == folder.id } + folder }
    }

    override suspend fun markDeleted(id: String, now: Long) {
        items.update { list -> list.map { if (it.id == id) it.copy(deleted = true, changedAt = now) else it } }
    }

    override suspend fun latestChange(): Long? = items.value.maxOfOrNull { it.changedAt }
    override suspend fun changedSince(since: Long): List<NoteFolder> = items.value.filter { it.changedAt > since }
    override suspend fun findById(id: String): NoteFolder? = items.value.firstOrNull { it.id == id }
    override suspend fun eraseUpTo(through: Long) {
        items.update { list -> list.filter { it.changedAt > through } }
    }
}
