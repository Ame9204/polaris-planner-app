package dev.ame.polaris.notes

import dev.ame.polaris.util.hhmm
import dev.ame.polaris.util.shortDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// Pure logic for the Notes page: no UI, no database, easy to test.

/**
 * The first line of text in [body], without Markdown symbols, for the list preview.
 * "## **Shopping** list" -> "Shopping list"
 */
fun previewText(body: String, maxLength: Int = 80): String {
    val plain = parseNote(body).firstNotNullOfOrNull { block ->
        val text = block.table?.rows?.first()?.filter { it.isNotBlank() }?.joinToString(", ") ?: block.text
        plainInline(text.trim().lineSequence().first()).trim().ifEmpty { null }
    } ?: return ""
    return if (plain.length > maxLength) plain.take(maxLength).trimEnd() + "…" else plain
}

/** "2/5" when a note has checkboxes: how many are ticked. */
fun checkProgress(body: String): String? {
    if ('[' !in body) return null
    val checks = parseNote(body).filter { it.kind == BlockKind.Check }
    return if (checks.isEmpty()) null else "${checks.count { it.checked }}/${checks.size}"
}

/** The title to show in the list. Untitled notes use their first line instead. */
fun displayTitle(note: Note): String = when {
    note.title.isNotBlank() -> note.title.trim()
    note.body.isNotBlank() -> previewText(note.body, maxLength = 40)
    else -> "Untitled"
}

/** "14:05" for edits made today, otherwise "12 Nov". */
fun updatedLabel(millis: Long, today: LocalDate, zone: TimeZone = TimeZone.currentSystemDefault()): String {
    val at = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
    return if (at.date == today) hhmm(at.time) else shortDate(at.date)
}
