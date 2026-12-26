package dev.ame.polaris.notes

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class NoteDocumentTest {

    private var time = 0L
    private var saved: String? = null
    private fun open(markdown: String) = NoteDocument(markdown, clock = { time }, onChange = { saved = it })
    private val NoteDocument.markdown get() = blocks.toMarkdown()

    /** Puts the cursor in block [index], like tapping it. */
    private fun NoteDocument.tap(index: Int, at: Int = blocks[index].text.length) {
        focused(Spot(blocks[index].id))
        select(active!!, TextRange(at))
    }

    /** Types [text] at the cursor, one character at a time, like a keyboard. */
    private fun NoteDocument.write(text: String) = text.forEach { insert(it.toString()) }

    private fun NoteDocument.insert(text: String) {
        val old = textAt(active!!)
        type(active!!, old.take(selection.min) + text + old.drop(selection.max), TextRange(selection.min + text.length))
    }

    @Test
    fun typingMarkdownFormatsAsYouGo() {
        val doc = open("")
        doc.tap(0)
        doc.write("# Trip\nPack:\n- [ ] socks\nshoes\n\n1. drive\n2. sleep")
        // The list carries on by itself after Enter, and Enter on an empty item ends it.
        // The typed "2. " stays as text, because the item is already numbered 2.
        assertEquals("# Trip\nPack:\n- [ ] socks\n- [ ] shoes\n1. drive\n2. 2. sleep", doc.markdown)
        assertEquals(doc.markdown, saved)
    }

    @Test
    fun openingANoteSavesNothing() {
        open("* a\n* b")
        assertNull(saved)
    }

    @Test
    fun enterSplitsALineAndKeepsTicks() {
        val doc = open("- [x] onetwo")
        doc.tap(0, at = 3)
        doc.write("\n")
        assertEquals("- [x] one\n- [ ] two", doc.markdown)

        val top = open("- [x] one")
        top.tap(0, at = 0)
        top.write("\n")
        assertEquals("- [ ] \n- [x] one", top.markdown)
    }

    @Test
    fun backspaceAtStartStepsBackThenJoins() {
        val doc = open("one\n- a\n    - two")
        doc.tap(2, at = 0)
        doc.backspaceAtStart(doc.active!!)
        assertEquals("one\n- a\n- two", doc.markdown)
        doc.backspaceAtStart(doc.active!!)
        assertEquals("one\n- a\ntwo", doc.markdown)
        doc.backspaceAtStart(doc.active!!)
        assertEquals("one\n- atwo", doc.markdown)
        assertEquals(TextRange(1), doc.selection)
    }

    @Test
    fun pastingLinesMakesBlocks() {
        val doc = open("- start end")
        doc.tap(0, at = 6)
        doc.insert("A\nB\n- C")
        assertEquals("- start A\n- B\n- Cend", doc.markdown)
        assertEquals(TextRange(1), doc.selection) // right after what was pasted

        val table = open("")
        table.tap(0)
        table.insert("| a | b |\n|---|---|\n| 1 | 2 |")
        assertEquals(BlockKind.Table, table.blocks.single().kind)
    }

    @Test
    fun undoTakesBackABurstOfTypingAndRedoReturnsIt() {
        val doc = open("")
        doc.tap(0)
        doc.write("hello")
        time += 5_000
        doc.write(" there")
        doc.undo()
        assertEquals("hello", doc.markdown)
        doc.undo()
        assertEquals("", doc.markdown)
        assertFalse(doc.canUndo)
        doc.redo()
        doc.redo()
        assertEquals("hello there", doc.markdown)
        assertEquals("hello there", saved)
    }

    @Test
    fun boldGoesOnAndOff() {
        val doc = open("a word here")
        doc.tap(0)
        doc.select(doc.active!!, TextRange(2, 7)) // "word ", with the space
        doc.wrap("**")
        assertEquals("a **word** here", doc.markdown)
        doc.wrap("*")
        assertEquals("a ***word*** here", doc.markdown)
        doc.wrap("*")
        assertEquals("a **word** here", doc.markdown)
        doc.wrap("**")
        assertEquals("a word here", doc.markdown)
    }

    @Test
    fun toolbarChangesTheCurrentLine() {
        val doc = open("milk")
        doc.tap(0)
        doc.toggleKind(BlockKind.Check)
        doc.toggleChecked(doc.blocks[0].id)
        assertEquals("- [x] milk", doc.markdown)
        doc.toggleKind(BlockKind.Bullet)
        assertEquals("- milk", doc.markdown)
        doc.cycleHeading()
        doc.cycleHeading()
        assertEquals("## milk", doc.markdown)
        doc.cycleHeading()
        doc.cycleHeading()
        assertEquals("milk", doc.markdown)
        doc.toggleKind(BlockKind.Code)
        doc.write("\ntea")
        assertEquals("```\nmilk\ntea\n```", doc.markdown)
        doc.toggleKind(BlockKind.Code)
        assertEquals("milk\ntea", doc.markdown)
    }

    @Test
    fun itemsNestOnlyUnderAnotherItem() {
        val doc = open("- a\n- b")
        doc.tap(0)
        doc.indent(+1)
        assertEquals("- a\n- b", doc.markdown)
        doc.tap(1)
        doc.indent(+1)
        assertEquals("- a\n    - b", doc.markdown)
        doc.move(-1)
        assertEquals("- b\n- a", doc.markdown)
    }

    @Test
    fun tablesGrowAndShrink() {
        val doc = open("")
        doc.tap(0)
        doc.insertTable()
        doc.write("Item")
        doc.nextCell(doc.active!!, +1)
        doc.write("Price\nRM5\nRM6\n") // Enter goes down; in the last row it adds one
        assertEquals("| Item | Price |\n| --- | --- |\n|  | RM5 |\n|  | RM6 |\n|  |  |\n", doc.markdown)
        doc.deleteRow()
        doc.addColumn()
        doc.write("x")
        assertEquals("| Item | Price |  |\n| --- | --- | --- |\n|  | RM5 |  |\n|  | RM6 | x |\n", doc.markdown)
        repeat(3) { doc.deleteColumn() }
        assertEquals("\n", doc.markdown) // no columns left: the table goes too
        doc.undo()
        assertEquals(BlockKind.Table, doc.blocks.first().kind)
    }

    @Test
    fun threeDashesMakeADivider() {
        val doc = open("")
        doc.tap(0)
        doc.write("---after")
        assertEquals("---\nafter", doc.markdown)
        doc.select(doc.active!!, TextRange(0))
        doc.backspaceAtStart(doc.active!!)
        assertEquals("after", doc.markdown)
    }

    @Test
    fun linksAreFoundAtTheCursor() {
        val doc = open("see [here](https://a.com) ok")
        doc.tap(0, at = 6)
        assertEquals("https://a.com", doc.linkAtCursor())
        doc.tap(0, at = 1)
        assertNull(doc.linkAtCursor())
    }

    @Test
    fun toolbarStillWorksAfterAMouseClickTakesTheFocus() {
        val doc = open("milk")
        doc.tap(0, at = 2)
        doc.unfocused(doc.active!!) // what pressing a button with the mouse does first
        doc.toggleKind(BlockKind.Check)
        assertEquals("- [ ] milk", doc.markdown)
        assertEquals(TextRange(2), doc.request?.selection) // and the cursor goes back

        doc.stopEditing() // now in the title: the toolbar has nothing to act on
        doc.toggleKind(BlockKind.Bullet)
        assertEquals("- [ ] milk", doc.markdown)
    }
}
