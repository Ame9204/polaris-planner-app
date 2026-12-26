package dev.ame.polaris.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import dev.ame.polaris.util.nowMillis

/** A place you can type: a block, or one cell of a table block. */
data class Spot(val block: Long, val row: Int = -1, val column: Int = -1)

/** Asks the field at [spot] to take the cursor. A new object each time, so asking twice works. */
class CursorRequest(val spot: Spot, val selection: TextRange) {
    /** The field has taken the cursor, so a line scrolled back into view mustn't take it again. */
    var done = false
}

/**
 * An open note: its blocks, where the cursor is, undo, and everything the keyboard and toolbar
 * can do to it. No UI in here, so it can be tested. [onChange] gets the new Markdown to save.
 */
class NoteDocument(
    markdown: String,
    private val clock: () -> Long = ::nowMillis,
    private val onChange: (String) -> Unit = {},
) {
    var blocks by mutableStateOf(parseNote(markdown))
        private set

    /**
     * Where the cursor is, or was last. It's kept when the field loses focus, because on desktop
     * pressing a toolbar button with the mouse does exactly that, just before the click arrives.
     */
    var active by mutableStateOf<Spot?>(null)
        private set

    /** Whether the cursor is really in the field at [active] right now. */
    var hasFocus by mutableStateOf(false)
        private set
    var selection by mutableStateOf(TextRange.Zero)
        private set
    var request by mutableStateOf<CursorRequest?>(null)
        private set

    val activeBlock: Block? get() = active?.let { spot -> blocks.firstOrNull { it.id == spot.block } }

    // ---------- Undo ----------

    private class Snapshot(val blocks: List<Block>, val spot: Spot?, val selection: TextRange)

    private var past by mutableStateOf(emptyList<Snapshot>())
    private var future by mutableStateOf(emptyList<Snapshot>())
    private var typingIn: Spot? = null
    private var typedAt = 0L

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun undo() {
        val target = past.lastOrNull() ?: return
        past = past.dropLast(1)
        future = future + Snapshot(blocks, active, selection)
        goTo(target)
    }

    fun redo() {
        val target = future.lastOrNull() ?: return
        future = future.dropLast(1)
        past = past + Snapshot(blocks, active, selection)
        goTo(target)
    }

    private fun goTo(target: Snapshot) {
        typingIn = null
        blocks = target.blocks
        target.spot?.let { place(it, target.selection) }
        onChange(blocks.toMarkdown())
    }

    /** Every change ends here. [typing]: a burst of typing in one place is undone in one go. */
    private fun change(new: List<Block>, typing: Spot? = null) {
        val now = clock()
        val sameBurst = typing != null && typing == typingIn && now - typedAt < 1_000
        if (!sameBurst) past = (past + Snapshot(blocks, active, selection)).takeLast(200)
        typingIn = typing
        typedAt = now
        future = emptyList()
        blocks = tidy(new)
        onChange(blocks.toMarkdown())
    }

    // ---------- Cursor ----------

    fun focused(spot: Spot) {
        active = spot
        hasFocus = true
    }

    fun unfocused(spot: Spot) {
        if (active == spot) hasFocus = false
    }

    /** Puts the cursor back where it was, after a toolbar button took the focus away. */
    fun resume() {
        val spot = active ?: return
        if (!hasFocus && request?.done != false) place(spot, selection)
    }

    /** Writing somewhere else now (the title), so the toolbar isn't about this text any more. */
    fun stopEditing() {
        active = null
        hasFocus = false
    }

    fun select(spot: Spot, range: TextRange) {
        if (active == spot) selection = range
    }

    private fun place(spot: Spot, range: TextRange) {
        active = spot
        selection = range
        request = CursorRequest(spot, range)
    }

    private fun place(spot: Spot, at: Int) = place(spot, TextRange(at))

    fun textAt(spot: Spot): String {
        val block = blocks.firstOrNull { it.id == spot.block } ?: return ""
        return block.table?.rows?.getOrNull(spot.row)?.getOrNull(spot.column) ?: block.text
    }

    /** Moves the cursor to the block above (-1) or below (+1), or the next row in a table. */
    fun leave(spot: Spot, direction: Int) {
        val index = indexOf(spot).takeIf { it >= 0 } ?: return
        val table = blocks[index].table
        if (table != null && spot.row + direction in table.rows.indices) {
            val next = spot.copy(row = spot.row + direction)
            place(next, textAt(next).length)
            return
        }
        var i = index + direction
        while (i in blocks.indices && blocks[i].kind == BlockKind.Divider) i += direction
        val target = blocks.getOrNull(i) ?: return
        val next = target.table?.let { Spot(target.id, if (direction > 0) 0 else it.rows.lastIndex, 0) } ?: Spot(target.id)
        place(next, if (direction > 0) 0 else textAt(next).length)
    }

    /** Puts the cursor at the end, adding an empty line if the note ends in a table or divider. */
    fun writeAtEnd() {
        val last = blocks.last()
        if (last.kind == BlockKind.Table || last.kind == BlockKind.Divider || last.kind == BlockKind.Code) {
            val line = Block()
            change(blocks + line)
            place(Spot(line.id), 0)
        } else {
            place(Spot(last.id), last.text.length)
        }
    }

    /** Puts the cursor at the start (Enter in the title). */
    fun writeAtStart() {
        val first = blocks.first()
        if (first.kind == BlockKind.Divider) return
        place(if (first.table != null) Spot(first.id, 0, 0) else Spot(first.id), 0)
    }

    private fun indexOf(spot: Spot) = blocks.indexOfFirst { it.id == spot.block }

    private fun replace(index: Int, vararg with: Block) = blocks.take(index) + with + blocks.drop(index + 1)

    // ---------- Typing ----------

    /** The field at [spot] now says [text], with the cursor at [range]. */
    fun type(spot: Spot, text: String, range: TextRange) {
        val index = indexOf(spot).takeIf { it >= 0 } ?: return
        val block = blocks[index]
        val old = textAt(spot)
        if (text == old) return select(spot, range)
        val enter = text.count { it == '\n' } == old.count { it == '\n' } + 1 && text.length == old.length + 1

        when {
            block.table != null -> when {
                enter -> nextRow(spot)
                else -> {
                    change(replace(index, block.withCell(spot, text.replace('\n', ' '))), typing = spot)
                    selection = range
                }
            }
            block.kind == BlockKind.Code || '\n' !in text -> {
                val converted = if (block.kind == BlockKind.Code) null else shortcut(block, text)
                if (converted == null) {
                    change(replace(index, block.copy(text = text)), typing = spot)
                    active = spot
                    selection = range
                } else if (converted.kind == BlockKind.Divider) {
                    insertDividerAt(index)
                } else {
                    change(replace(index, converted))
                    place(spot, (range.end - (text.length - converted.text.length)).coerceAtLeast(0))
                }
            }
            enter -> pressEnter(index, text)
            else -> paste(index, text, range.end)
        }
    }

    /** "- ", "1. ", "# ", "> ", "[] " or "---" at the start of a line turn it into that kind of block. */
    private fun shortcut(block: Block, text: String): Block? {
        if (block.kind == BlockKind.Text || block.kind == BlockKind.Bullet) {
            Regex("""^\[([ xX]?)] (.*)$""").find(text)?.let {
                return block.copy(kind = BlockKind.Check, text = it.groupValues[2], checked = it.groupValues[1].isNotBlank())
            }
        }
        if (block.kind != BlockKind.Text) return null
        val parsed = parseLine(text)
        return if (parsed.kind == BlockKind.Text) null else parsed.copy(id = block.id, indent = 0)
    }

    private fun pressEnter(index: Int, text: String) {
        val block = blocks[index]
        val at = text.indexOf('\n')
        val before = text.take(at)
        val after = text.drop(at + 1)
        val spot = Spot(block.id)
        when {
            // Enter on an empty item ends the list
            (block.isList || block.kind == BlockKind.Quote) && before.isBlank() && after.isBlank() -> stepBack(index)

            // ``` or ```kotlin starts a code block
            block.kind == BlockKind.Text && after.isEmpty() && before.startsWith("```") && '`' !in before.drop(3) -> {
                change(replace(index, block.copy(kind = BlockKind.Code, text = "", language = before.drop(3).trim())))
                place(spot, 0)
            }

            // At the very start: a new empty line goes above, and this one stays as it is
            before.isEmpty() -> {
                change(replace(index, following(block, ""), block))
                place(spot, 0)
            }

            else -> {
                val next = following(block, after)
                change(replace(index, block.copy(text = before), next))
                place(Spot(next.id), 0)
            }
        }
    }

    /** What Enter makes after [block]: another item of the same list, or plain text after a heading. */
    private fun following(block: Block, text: String): Block =
        if (block.isList || block.kind == BlockKind.Quote) Block(block.kind, text, block.indent) else Block(text = text)

    private fun paste(index: Int, text: String, cursor: Int) {
        val block = blocks[index]
        val added = if (block.kind == BlockKind.Text && block.text.isEmpty()) {
            parseNote(text)
        } else {
            val lines = parseNote(text.substringAfter('\n')).map {
                // Plain lines pasted into a list become items
                if (block.isList && it.kind == BlockKind.Text && it.text.isNotBlank()) following(block, it.text.trim()) else it
            }
            listOf(block.copy(text = text.substringBefore('\n'))) + lines
        }
        change(replace(index, *added.toTypedArray()))
        val last = blocks[index + added.size - 1]
        val spot = last.table?.let { Spot(last.id, it.rows.lastIndex, it.columns - 1) } ?: Spot(last.id)
        if (last.kind != BlockKind.Divider) place(spot, (textAt(spot).length - (text.length - cursor)).coerceAtLeast(0))
    }

    /** Backspace with the cursor at the very start of a field. */
    fun backspaceAtStart(spot: Spot) {
        val index = indexOf(spot).takeIf { it >= 0 } ?: return
        val block = blocks[index]
        if (block.table != null) return
        if (block.kind == BlockKind.Code) {
            if (block.text.isEmpty()) stepBack(index)
            return
        }
        if (block.kind != BlockKind.Text) return stepBack(index)
        val above = blocks.getOrNull(index - 1) ?: return
        when {
            above.kind == BlockKind.Divider -> {
                change(blocks - above)
                place(spot, 0)
            }
            above.isLine -> join(index - 1)
            // Can't join a code block or table, but an empty line below one can go
            block.text.isEmpty() -> {
                change(blocks - block)
                leaveInto(above)
            }
        }
    }

    /** Delete with the cursor at the very end of a line. */
    fun deleteAtEnd(spot: Spot) {
        val index = indexOf(spot).takeIf { it >= 0 } ?: return
        if (blocks[index].isLine && blocks.getOrNull(index + 1)?.isLine == true) join(index)
        else if (blocks.getOrNull(index + 1)?.kind == BlockKind.Divider) remove(blocks[index + 1].id)
    }

    private fun join(index: Int) {
        val first = blocks[index]
        val second = blocks[index + 1]
        change(blocks.take(index) + first.copy(text = first.text + second.text) + blocks.drop(index + 2))
        place(Spot(first.id), first.text.length)
    }

    private fun leaveInto(block: Block) {
        val spot = block.table?.let { Spot(block.id, it.rows.lastIndex, it.columns - 1) } ?: Spot(block.id)
        place(spot, textAt(spot).length)
    }

    /** A nested item moves out one level; anything else becomes plain text. */
    private fun stepBack(index: Int) {
        val block = blocks[index]
        val new = if (block.indent > 0) block.copy(indent = block.indent - 1) else Block(text = block.text, id = block.id)
        change(replace(index, new))
        place(Spot(block.id), 0)
    }

    // ---------- Toolbar ----------

    fun toggleChecked(id: Long) {
        change(blocks.map { if (it.id == id) it.copy(checked = !it.checked) else it })
    }

    /** Makes the current line a [kind], or plain text again if it already is one. */
    fun toggleKind(kind: BlockKind) {
        val block = activeBlock ?: return
        if (block.table != null) return
        val index = blocks.indexOf(block)
        val target = if (block.kind == kind) BlockKind.Text else kind
        if (block.kind == BlockKind.Code) {
            // Each line of the code becomes a line of its own
            val lines = block.text.split("\n").mapIndexed { i, line -> Block(target, line, id = if (i == 0) block.id else Block().id) }
            change(replace(index, *lines.toTypedArray()))
            place(Spot(block.id), minOf(selection.end, lines.first().text.length))
        } else {
            val stillList = target == BlockKind.Bullet || target == BlockKind.Number || target == BlockKind.Check
            change(replace(index, Block(target, block.text, if (stillList) block.indent else 0, id = block.id)))
            place(Spot(block.id), selection)
        }
    }

    /** Text, big heading, medium, small, then text again. */
    fun cycleHeading() {
        val block = activeBlock?.takeIf { it.isLine } ?: return
        val new = when {
            block.kind != BlockKind.Heading -> Block(BlockKind.Heading, block.text, level = 1, id = block.id)
            block.level < 3 -> block.copy(level = block.level + 1)
            else -> Block(text = block.text, id = block.id)
        }
        change(replace(blocks.indexOf(block), new))
        place(Spot(block.id), selection)
    }

    /** Nests a list item one deeper (+1) or takes it out (-1). */
    fun indent(by: Int) {
        val block = activeBlock?.takeIf { it.isList } ?: return
        val new = tidy(replace(blocks.indexOf(block), block.copy(indent = block.indent + by)))
        if (new == blocks) return
        change(new)
        place(Spot(block.id), selection)
    }

    /** Moves the current block one place up (-1) or down (+1). */
    fun move(by: Int) {
        val spot = active ?: return
        val index = indexOf(spot).takeIf { it >= 0 } ?: return
        if (index + by !in blocks.indices) return
        val new = blocks.toMutableList()
        new.add(index + by, new.removeAt(index))
        change(new)
        place(spot, selection)
    }

    /** Puts [mark] (like **) around the selected text, or takes it away if it's already there. */
    fun wrap(mark: String) {
        val spot = active ?: return
        val block = activeBlock?.takeIf { it.kind != BlockKind.Code } ?: return
        val text = textAt(spot)
        var start = selection.min.coerceAtMost(text.length)
        var end = selection.max.coerceAtMost(text.length)
        // **word ** isn't bold in Markdown, so leave spaces at the edges out
        while (start < end && text[start] == ' ') start++
        while (end > start && text[end - 1] == ' ') end--

        val before = text.take(start)
        val inner = text.substring(start, end)
        val after = text.drop(end)
        // A single * next to another one belongs to **bold**, not to *italic*
        val alone = mark.length > 1 || !(before.endsWith(mark + mark) && !before.endsWith(mark + mark + mark))
        val wrapped = before.endsWith(mark) && after.startsWith(mark) && alone
        val (new, at) = if (wrapped) {
            (before.dropLast(mark.length) + inner + after.drop(mark.length)) to start - mark.length
        } else {
            (before + mark + inner + mark + after) to start + mark.length
        }
        val index = blocks.indexOf(block)
        change(replace(index, if (block.table != null) block.withCell(spot, new) else block.copy(text = new)))
        place(spot, TextRange(at, at + inner.length))
    }

    /** The web address at the cursor, if it's on a link. */
    fun linkAtCursor(): String? {
        val spot = active ?: return null
        if (activeBlock?.kind == BlockKind.Code) return null
        return inlineMarkup(textAt(spot)).spans
            .firstOrNull { it.url != null && selection.end in it.start..it.end }?.url
    }

    fun remove(id: Long) = change(blocks.filter { it.id != id })

    /** For editing the whole note as Markdown text. */
    fun replaceAll(markdown: String) {
        if (markdown == blocks.toMarkdown()) return
        active = null
        change(parseNote(markdown))
    }

    fun insertDivider() {
        val block = activeBlock ?: return
        val index = blocks.indexOf(block)
        if (block.kind == BlockKind.Text && block.text.isEmpty()) insertDividerAt(index)
        else {
            val line = Block()
            change(replace(index, block, Block(BlockKind.Divider), line))
            place(Spot(line.id), 0)
        }
    }

    /** Block [index] becomes a divider, with an empty line after it to carry on writing. */
    private fun insertDividerAt(index: Int) {
        val line = Block()
        change(replace(index, Block(BlockKind.Divider), line))
        place(Spot(line.id), 0)
    }

    // ---------- Tables ----------

    fun insertTable() {
        val block = activeBlock ?: return
        val index = blocks.indexOf(block)
        val table = Block(BlockKind.Table, table = NoteTable(List(3) { List(2) { "" } }))
        val kept = if (block.kind == BlockKind.Text && block.text.isEmpty()) emptyList() else listOf(block)
        val after = if (index == blocks.lastIndex) listOf(Block()) else emptyList() // somewhere to write below it
        change(replace(index, *(kept + table + after).toTypedArray()))
        place(Spot(table.id, 0, 0), 0)
    }

    private fun Block.withCell(spot: Spot, text: String) = withRows { rows ->
        rows.mapIndexed { r, row -> if (r != spot.row) row else row.mapIndexed { c, cell -> if (c == spot.column) text else cell } }
    }

    private fun Block.withRows(edit: (List<List<String>>) -> List<List<String>>) = copy(table = table!!.copy(rows = edit(table.rows)))

    /** Runs [edit] on the table the cursor is in. */
    private fun editTable(edit: (Spot, Block, NoteTable) -> Pair<Block?, Spot>) {
        val spot = active ?: return
        val block = activeBlock ?: return
        val (new, next) = edit(spot, block, block.table ?: return)
        val index = blocks.indexOf(block)
        if (new == null) {
            val line = Block() // the table is gone; leave the cursor on an empty line in its place
            change(replace(index, line))
            place(Spot(line.id), 0)
        } else {
            change(replace(index, new))
            place(next, textAt(next).length)
        }
    }

    fun addRow() = editTable { spot, block, table ->
        val at = spot.row + 1
        block.withRows { it.take(at) + listOf(List(table.columns) { "" }) + it.drop(at) } to spot.copy(row = at)
    }

    fun addColumn() = editTable { spot, block, table ->
        val at = spot.column + 1
        val rows = table.rows.map { it.take(at) + "" + it.drop(at) }
        block.copy(table = NoteTable(rows, table.align.take(at) + "---" + table.align.drop(at))) to spot.copy(column = at)
    }

    fun deleteRow() = editTable { spot, block, table ->
        val rows = table.rows.filterIndexed { r, _ -> r != spot.row }
        (if (rows.isEmpty()) null else block.withRows { rows }) to spot.copy(row = spot.row.coerceAtMost(rows.lastIndex))
    }

    fun deleteColumn() = editTable { spot, block, table ->
        fun <T> List<T>.without() = filterIndexed { c, _ -> c != spot.column }
        val new = if (table.columns == 1) null else NoteTable(table.rows.map { it.without() }, table.align.without())
        new?.let { block.copy(table = it) } to spot.copy(column = spot.column.coerceAtMost(table.columns - 2))
    }

    fun deleteTable() = editTable { spot, _, _ -> null to spot }

    /** Enter in a table: the cell below, adding a row at the end. */
    private fun nextRow(spot: Spot) {
        active = spot
        val table = activeBlock?.table ?: return
        if (spot.row == table.rows.lastIndex) addRow() else leave(spot, +1)
    }

    /** Tab in a table: the next cell, or the one before. Tab in the last cell adds a row. */
    fun nextCell(spot: Spot, direction: Int) {
        active = spot
        val table = activeBlock?.table ?: return
        val cell = spot.row * table.columns + spot.column + direction
        if (cell < 0) return
        if (cell >= table.rows.size * table.columns) {
            active = spot.copy(column = 0)
            return addRow()
        }
        val next = Spot(spot.block, cell / table.columns, cell % table.columns)
        place(next, textAt(next).length)
    }
}
