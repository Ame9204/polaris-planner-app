package dev.ame.polaris.sync

import dev.ame.polaris.data.SettingDao
import dev.ame.polaris.data.put
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant

/** Whether this device's data may sync with the account that just signed in. */
enum class Claim {
    /** Yes: it's this account's data (or nobody's yet). */
    Ok,
    /** It's another account's data, all safely uploaded. Continuing erases it from this device. */
    NeedsConfirm,
    /** It's another account's data, and some changes were never uploaded. Erasing would lose them. */
    Unsent,
}

/** What one sync round did. */
data class SyncReport(val pushed: Int, val pulled: Int)

/**
 * One sync round = for each table: push local changes up, then pull other devices' changes down.
 *
 * Progress is remembered per table in the settings table:
 *  - "sync.<table>.uploaded": the newest local changedAt already uploaded. Starts at -1, so the
 *    very first sync uploads everything (including rows from before sync existed, changedAt 0).
 *    (1.0.0 called this "pushed" and could skip edits when clocks differed. The new name makes
 *    every device upload everything once more, which rescues any edit that was skipped.)
 *  - "sync.<table>.pulled": the server timestamp of the newest change already downloaded.
 *    It's the *server's* clock, so an edit made offline and uploaded hours later still has a
 *    new timestamp, and is never missed.
 *
 * Every step can safely run twice (same rows in, same result), so a sync that fails halfway
 * just picks up where it left off next time.
 */
class SyncEngine(
    private val tables: List<SyncTable<*, *>>,
    private val remote: SyncRemote,
    private val settings: SettingDao,
    private val pageSize: Int = 500,
) {
    suspend fun syncOnce(): SyncReport {
        var pushed = 0
        var pulled = 0
        for (table in tables) {
            pushed += push(table)
            pulled += pull(table)
        }
        return SyncReport(pushed, pulled)
    }

    private suspend fun push(table: SyncTable<*, *>): Int {
        val since = uploadedThrough(table)
        val (rows, newest) = table.localChanges(since)
        if (rows.isEmpty() || newest == null) return 0
        rows.chunked(pageSize).forEach { remote.push(table.name, it) }
        settings.put(uploadedKey(table), newest.toString())
        return rows.size
    }

    private suspend fun pull(table: SyncTable<*, *>): Int {
        val key = "sync.${table.name}.pulled"
        var since = settings.get(key)
        var stored = 0
        while (true) {
            // "at or after": several rows can share a timestamp, so re-read the boundary row
            // rather than risk skipping one. Re-applying a row is harmless.
            val page = remote.pull(table.name, since, pageSize)
            if (page.isEmpty()) break
            stored += table.applyFromCloud(page) { it.id() }
            // Compare as real times (the server may write "…44.1+00:00" or "…44.123456+00:00")
            val newest = page.maxBy { Instant.parse(it.syncedAt()) }.syncedAt()
            if (newest != since) settings.put(key, newest)
            if (page.size < pageSize || newest == since) break
            since = newest
        }
        return stored
    }

    /**
     * Call after signing in and before syncing. This device's data belongs to one account at a
     * time; mixing two would upload one person's rows to the other's account. Switching to a
     * different account therefore starts empty, but only with [replace] (the user said yes),
     * and never while something hasn't been uploaded yet.
     */
    suspend fun claim(userId: String, replace: Boolean = false): Claim {
        val owner = settings.get(OWNER)
        if (owner == userId) return Claim.Ok
        if (owner != null) {
            if (tables.any { it.hasChangesSince(uploadedThrough(it)) }) return Claim.Unsent
            if (!replace) return Claim.NeedsConfirm
            // Only rows that are known to be uploaded are erased
            for (table in tables) table.erase(uploadedThrough(table))
            reset()
        }
        settings.put(OWNER, userId) // last, so if this is interrupted it simply runs again
        return Claim.Ok
    }

    private fun uploadedKey(table: SyncTable<*, *>) = "sync.${table.name}.uploaded"

    private suspend fun uploadedThrough(table: SyncTable<*, *>): Long =
        settings.get(uploadedKey(table))?.toLongOrNull() ?: -1L

    /** Forget all progress, so the next sync starts from scratch (when switching accounts). */
    suspend fun reset() {
        for (table in tables) {
            settings.remove(uploadedKey(table))
            settings.remove("sync.${table.name}.pulled")
        }
    }

    companion object {
        /** Setting: the user id of the account this device's data belongs to. */
        const val OWNER = "sync.owner"
    }
}

private fun JsonObject.id(): String = getValue("id").jsonPrimitive.content
private fun JsonObject.syncedAt(): String = getValue("synced_at").jsonPrimitive.content
