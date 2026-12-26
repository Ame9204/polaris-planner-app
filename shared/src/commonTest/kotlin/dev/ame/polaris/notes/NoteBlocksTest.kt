package dev.ame.polaris.notes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteBlocksTest {

    private fun kinds(markdown: String) = parseNote(markdown).map { it.kind }

    /** Opening and saving a note without editing must not change it. */
    private fun assertUnchanged(markdown: String) = assertEquals(markdown, parseNote(markdown).toMarkdown())

    @Test
    fun ordinaryNotesSurviveARoundTrip() {
        assertUnchanged("")
        assertUnchanged("one\n\n\ntwo\n")
        assertUnchanged("# Title\n### Small\n###### Tiny\n> quote\n---\ntext")
        assertUnchanged("- a\n    - b\n        - c\n- [ ] todo\n- [x] done")
        assertUnchanged("3. three\n4. four\n\n5. five")
        assertUnchanged("```kotlin\nval x = 1\n\n# not a heading\n- not a list\n```")
        assertUnchanged("| a | b |\n| --- | :-: |\n| 1 \\| 2 |  |")
        assertUnchanged("![image](x.png)\n<b>html</b>\n#nospace\n    indented\n**bold** start")
    }

    @Test
    fun unusualSpellingsAreTidiedButKept() {
        assertEquals("- a\n    - b\n- c", parseNote("* a\r\n  * b\r\n+ c").toMarkdown())
        assertEquals("1. a\n    - b\n2. c", parseNote("1) a\n   - b\n2) c").toMarkdown())
        // A row longer than the header keeps its extra cell
        assertEquals("| a |  |\n| --- | --- |\n| 1 | 2 |", parseNote("a |\n--- |\n1 | 2").toMarkdown())
    }

    @Test
    fun anUnclosedCodeFenceDoesNotSwallowTheNote() {
        assertEquals(listOf(BlockKind.Text, BlockKind.Heading), kinds("```\n# Still a heading"))
    }

    @Test
    fun codeContainingAFenceStaysOneBlock() {
        val code = listOf(Block(BlockKind.Code, "```\ninner\n```"))
        assertEquals("```\ninner\n```", parseNote(code.toMarkdown()).single().text)
    }

    @Test
    fun similarLookingTextIsNotFormatted() {
        assertEquals(listOf(BlockKind.Text, BlockKind.Text, BlockKind.Text), kinds("-5 degrees\n2.5 kg\na | b"))
    }

    @Test
    fun numbersCountPerLevel() {
        val blocks = parseNote("1. a\n    1. x\n    2. y\n2. b\ntext\n1. c")
        assertEquals(listOf(1, 1, 2, 2, 1), blocks.mapNotNull { listNumbers(blocks)[it.id] })
    }

    @Test
    fun inlineSymbolsAreFound() {
        assertEquals("bold italic both gone code site", plainInline("**bold** *italic* ***both*** ~~gone~~ `code` [site](https://a.com)"))
        assertEquals("snake_case_name 2 * 3 * 4 **", plainInline("snake_case_name 2 * 3 * 4 **"))
        assertEquals("teabis 2*3*4", plainInline("tea**b*i~~s~~*** 2*3*4"))
        assertEquals("**raw**", plainInline("`**raw**`"))
        val url = "https://a.com/x_y_z"
        assertEquals(listOf(InlineSpan(4, 4 + url.length, InlineStyle.Link, url)), inlineMarkup("see $url.").spans)
    }

    @Test
    fun previewSkipsEmptyAndSymbolOnlyLines() {
        assertEquals("milk", previewText("---\n- [ ] \n- [ ] milk"))
        assertEquals("Item, Price", previewText("| Item | Price |\n| --- | --- |"))
        assertEquals("", previewText("---\n\n"))
    }

    @Test
    fun progressCountsTickedBoxes() {
        assertEquals("1/2", checkProgress("- [x] a\ntext\n- [ ] b"))
        assertNull(checkProgress("[link](https://a.com)"))
        assertTrue(checkProgress("```\n- [ ] code\n```") == null)
    }
}
