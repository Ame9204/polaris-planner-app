package dev.ame.polaris.notes

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import dev.ame.polaris.util.changeTimeAfter
import kotlinx.coroutines.flow.Flow

/** A folder of notes. Each note says which folder it's in ([Note.folderId]). */
@Entity(tableName = "note_folders")
data class NoteFolder(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    // Sync bookkeeping, the same as on every other table (see Note)
    @ColumnInfo(defaultValue = "0")
    val changedAt: Long = 0,
    @ColumnInfo(defaultValue = "0")
    val deleted: Boolean = false,
)

/** Writes stamp `changedAt`, like in NoteDao, so sync knows what changed. */
@Dao
interface NoteFolderDao {

    @Query("SELECT * FROM note_folders WHERE deleted = 0 ORDER BY name COLLATE NOCASE, createdAt")
    fun observeAll(): Flow<List<NoteFolder>>

    /** Adds or renames a folder, or brings a deleted one back. */
    suspend fun upsert(folder: NoteFolder) = upsertRaw(folder.copy(changedAt = changeTime(), deleted = false))

    @Upsert
    suspend fun upsertRaw(folder: NoteFolder)

    /**
     * Only the folder goes; its notes stay. They keep pointing at it and show up outside
     * any folder, so undoing this puts them straight back in.
     */
    suspend fun delete(id: String) = markDeleted(id, changeTime())

    @Query("UPDATE note_folders SET deleted = 1, changedAt = :now WHERE id = :id")
    suspend fun markDeleted(id: String, now: Long)

    suspend fun changeTime(): Long = changeTimeAfter(latestChange())

    @Query("SELECT MAX(changedAt) FROM note_folders")
    suspend fun latestChange(): Long?

    /** Sync: every row changed after [since], deleted ones included. */
    @Query("SELECT * FROM note_folders WHERE changedAt > :since")
    suspend fun changedSince(since: Long): List<NoteFolder>

    /** Sync: one row by id, deleted or not. */
    @Query("SELECT * FROM note_folders WHERE id = :id")
    suspend fun findById(id: String): NoteFolder?

    /** Really erases rows last changed at or before [through]. Only for switching accounts. */
    @Query("DELETE FROM note_folders WHERE changedAt <= :through")
    suspend fun eraseUpTo(through: Long)
}
