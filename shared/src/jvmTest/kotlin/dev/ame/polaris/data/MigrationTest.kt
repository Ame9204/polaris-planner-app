package dev.ame.polaris.data

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.ame.polaris.notes.NoteFolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Opens a database made by an older version of the app, to check nothing in it is lost. */
class MigrationTest {

    /** Creates an empty database exactly as [version] did, from its saved schema. */
    private fun oldDatabase(version: Int, vararg inserts: String): File {
        val file = File.createTempFile("polaris-v$version", ".db").apply { delete() }
        val schema = Json.parseToJsonElement(File("schemas/dev.ame.polaris.data.PolarisDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        val connection = BundledSQLiteDriver().open(file.path)
        schema.getValue("entities").jsonArray.forEach {
            val table = it.jsonObject.getValue("tableName").jsonPrimitive.content
            connection.execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
        }
        schema.getValue("setupQueries").jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
        inserts.forEach(connection::execSQL)
        connection.execSQL("PRAGMA user_version = $version")
        connection.close()
        return file
    }

    @Test
    fun notesFromBeforeFoldersAreKept() = runTest {
        val file = oldDatabase(
            version = 9,
            "INSERT INTO notes (id, title, body, pinned, createdAt, updatedAt, changedAt, deleted) VALUES ('n', 'Ideas', '- [ ] one', 1, 1, 2, 3, 0)",
        )
        val db = Room.databaseBuilder<PolarisDatabase>(file.path).setDriver(BundledSQLiteDriver()).build()
        try {
            val note = db.noteDao().observeSearch("").first().single()
            assertEquals("Ideas" to "- [ ] one", note.title to note.body)
            assertEquals(3, note.changedAt)
            assertNull(note.folderId)

            db.noteFolderDao().upsert(NoteFolder("f", "Uni", createdAt = 1))
            db.noteDao().setFolder("n", "f")
            assertEquals("f", db.noteDao().observeSearch("").first().single().folderId)
        } finally {
            db.close()
            file.delete()
        }
    }
}
