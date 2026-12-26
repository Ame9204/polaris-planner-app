package dev.ame.polaris.notes

import kotlin.random.Random

// A note is stored as Markdown text, and edited as a list of blocks: one per line, except
// code and tables, which span several. This file turns one into the other. A line it doesn't
// recognise stays an ordinary text block, exactly as written, so nothing in a note gets lost.

enum class BlockKind { Text, Heading, Bullet, Number, Check, Quote, Code, Table, Divider }

data class Block(
    val kind: BlockKind = BlockKind.Text,
    val text: String = "",
    /** How deep a list item is nested. */
    val indent: Int = 0,
    val checked: Boolean = false,
    /** Headings: 1 (biggest) to 6. */
    val level: Int = 1,
    /** Set on the first item of a numbered list that doesn't start at 1. */
    val number: Int? = null,
    val table: NoteTable? = null,
    /** Code: the language after the opening ``` */
    val language: String = "",
    /** Only for the editor, to tell blocks apart. Not saved. */
    val id: Long = Random.nextLong(),
) {
    val isList: Boolean get() = kind == BlockKind.Bullet || kind == BlockKind.Number || kind == BlockKind.Check

    /** Has one line of text you can type in (so not code, tables or dividers). */
    val isLine: Boolean get() = isList || kind == BlockKind.Text || kind == BlockKind.Heading || kind == BlockKind.Quote
}

/** [rows] all have the same length; the first is the header. [align] is each column's "---", ":-:" or "--:". */
data class NoteTable(val rows: List<List<String>>, val align: List<String> = rows.first().map { "---" }) {
    val columns: Int get() = align.size
}

private val HeadingLine = Regex("""^(#{1,6})[ \t]+(.*)$""")
private val CheckLine = Regex("""^([ \t]*)[-*+][ \t]+\[([ xX])](?:[ \t]+(.*))?$""")
private val BulletLine = Regex("""^([ \t]*)[-*+][ \t]+(.*)$""")
private val NumberLine = Regex("""^([ \t]*)(\d{1,9})[.)][ \t]+(.*)$""")
private val QuoteLine = Regex("""^>[ \t]?(.*)$""")
private val DividerLine = Regex("""^(-{3,}|\*{3,}|_{3,})[ \t]*$""")
private val FenceLine = Regex("""^(`{3,}|~{3,})[ \t]*([^`]*)$""")
private val TableRule = Regex("""^[ \t]*\|?[ \t]*:?-+:?[ \t]*(\|[ \t]*:?-+:?[ \t]*)*\|?[ \t]*$""")

private fun indentWidth(spaces: String) = spaces.sumOf { if (it == '\t') 4L else 1L }.toInt()

/** One line on its own. For list items, `indent` is the number of spaces in front (not yet a level). */
fun parseLine(line: String): Block {
    DividerLine.find(line)?.let { return Block(BlockKind.Divider) }
    HeadingLine.find(line)?.let { return Block(BlockKind.Heading, it.groupValues[2], level = it.groupValues[1].length) }
    CheckLine.find(line)?.let {
        val (spaces, mark, text) = it.destructured
        return Block(BlockKind.Check, text, indentWidth(spaces), checked = mark != " ")
    }
    BulletLine.find(line)?.let { return Block(BlockKind.Bullet, it.groupValues[2], indentWidth(it.groupValues[1])) }
    NumberLine.find(line)?.let {
        val (spaces, number, text) = it.destructured
        return Block(BlockKind.Number, text, indentWidth(spaces), number = number.toInt())
    }
    QuoteLine.find(line)?.let { return Block(BlockKind.Quote, it.groupValues[1]) }
    return Block(text = line)
}

fun parseNote(markdown: String): List<Block> {
    val lines = markdown.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<Block>()
    val widths = mutableListOf<Int>() // the indents (in spaces) of the list items we're nested in
    var i = 0
    while (i < lines.size) {
        val line = lines[i]

        // Code. Without a closing fence it's just text; otherwise a stray ``` would swallow the note.
        val fence = FenceLine.find(line)
        if (fence != null) {
            val mark = fence.groupValues[1]
            val end = (i + 1..lines.lastIndex).firstOrNull { n ->
                val closing = lines[n].trimEnd()
                closing.length >= mark.length && closing.all { it == mark[0] }
            }
            if (end != null) {
                blocks += Block(BlockKind.Code, lines.subList(i + 1, end).joinToString("\n"), language = fence.groupValues[2].trim())
                widths.clear()
                i = end + 1
                continue
            }
        }

        // Table: a row with a |---|---| line under it, then every following row with a | in it
        if ('|' in line && i < lines.lastIndex && '|' in lines[i + 1] && TableRule.matches(lines[i + 1])) {
            var end = i + 2
            while (end < lines.size && '|' in lines[end]) end++
            val rows = (listOf(line) + lines.subList(i + 2, end)).map(::splitRow)
            val columns = rows.maxOf { it.size }
            val rule = splitRow(lines[i + 1])
            blocks += Block(
                BlockKind.Table,
                table = NoteTable(
                    rows.map { row -> List(columns) { row.getOrElse(it) { "" } } },
                    List(columns) { rule.getOrElse(it) { "---" } },
                ),
            )
            widths.clear()
            i = end
            continue
        }

        val block = parseLine(line)
        if (block.isList) {
            widths.removeAll { it >= block.indent }
            blocks += block.copy(indent = widths.size)
            widths += block.indent
        } else {
            if (line.isNotBlank()) widths.clear()
            blocks += block
        }
        i++
    }
    return tidy(blocks)
}

private fun splitRow(line: String): List<String> {
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    val row = line.trim().removePrefix("|")
    var i = 0
    while (i < row.length) {
        if (row[i] == '\\' && row.getOrNull(i + 1) == '|') {
            cell.append('|')
            i++
        } else if (row[i] == '|') {
            cells += cell.toString().trim()
            cell.clear()
        } else {
            cell.append(row[i])
        }
        i++
    }
    if (cell.isNotBlank() || cells.isEmpty()) cells += cell.toString().trim() // no closing |
    return cells
}

/** Keeps the list valid after a change: items nest one level at a time, and there's always a block. */
fun tidy(blocks: List<Block>): List<Block> {
    var deepest = 0
    val counting = mutableSetOf<Int>() // indents where a numbered list is already running
    return blocks.ifEmpty { listOf(Block()) }.map { block ->
        if (block.isList) {
            val indent = block.indent.coerceIn(0, deepest)
            deepest = indent + 1
            counting.removeAll { it > indent }
            val continues = block.kind == BlockKind.Number && !counting.add(indent)
            if (block.kind != BlockKind.Number) counting.remove(indent)
            val number = if (continues || block.number == 1) null else block.number
            if (indent == block.indent && number == block.number) block else block.copy(indent = indent, number = number)
        } else {
            counting.clear()
            if (block.kind != BlockKind.Text || block.text.isNotBlank()) deepest = 0
            block
        }
    }
}

/** The number to show in front of each numbered item, by block id. */
fun listNumbers(blocks: List<Block>): Map<Long, Int> {
    val current = mutableMapOf<Int, Int>() // by indent
    val result = mutableMapOf<Long, Int>()
    blocks.forEach { block ->
        if (!block.isList) {
            current.clear()
            return@forEach
        }
        current.keys.filter { it > block.indent }.forEach(current::remove)
        if (block.kind == BlockKind.Number) {
            val number = current[block.indent]?.plus(1) ?: block.number ?: 1
            current[block.indent] = number
            result[block.id] = number
        } else {
            current.remove(block.indent)
        }
    }
    return result
}

fun List<Block>.toMarkdown(): String {
    val numbers = listNumbers(this)
    return joinToString("\n") { block ->
        val spaces = "    ".repeat(block.indent)
        when (block.kind) {
            BlockKind.Text -> block.text
            BlockKind.Heading -> "#".repeat(block.level) + " " + block.text
            BlockKind.Bullet -> "$spaces- ${block.text}"
            BlockKind.Check -> "$spaces- [${if (block.checked) "x" else " "}] ${block.text}"
            BlockKind.Number -> "$spaces${numbers[block.id]}. ${block.text}"
            BlockKind.Quote -> "> ${block.text}"
            BlockKind.Divider -> "---"
            BlockKind.Code -> {
                // Longer than any run of ` inside, so the code can't end the block early
                val longest = Regex("`+").findAll(block.text).maxOfOrNull { it.value.length } ?: 0
                val fence = "`".repeat(maxOf(3, longest + 1))
                "$fence${block.language}\n${block.text}\n$fence"
            }
            BlockKind.Table -> {
                val table = block.table!!
                fun row(cells: List<String>) = cells.joinToString(" | ", "| ", " |") { it.replace("|", "\\|") }
                (listOf(row(table.rows.first()), row(table.align)) + table.rows.drop(1).map(::row)).joinToString("\n")
            }
        }
    }
}

// ---------- Inside a line: **bold**, *italic*, ~~crossed out~~, `code`, links ----------

enum class InlineStyle { Bold, Italic, Strike, Code, Link }

/** Text from [start] to [end] (without its symbols) has [style]. */
data class InlineSpan(val start: Int, val end: Int, val style: InlineStyle, val url: String? = null)

/** [symbols]: the ranges holding Markdown symbols, which are hidden unless you're editing that line. */
data class InlineMarkup(val spans: List<InlineSpan>, val symbols: List<IntRange>)

private val InlineCode = Regex("""`([^`]+)`""")
private val InlineLink = Regex("""\[([^\[\]]+)]\(((?:https?://|mailto:)[^)\s]+)\)""")
private val BareLink = Regex("""https?://[^\s<>)\]]*[^\s<>)\].,;:!?'"]""")
private val Bold = Regex("""\*\*(?!\s)(.+?)(?<!\s)\*\*(?!\*)|(?<!\w)__(?!\s)(.+?)(?<!\s)__(?!\w)""")
private val Strike = Regex("""~~(?!\s)(.+?)(?<!\s)~~""")
// * also works inside a word, but not between numbers: 2*3*4 is a sum
private val Italic = Regex("""(?<!\d)\*(?![\s*])([^*]+?)(?<!\s)\*(?!\d)|(?<!\w)_(?![\s_])([^_]+?)(?<!\s)_(?!\w)""")

fun inlineMarkup(text: String): InlineMarkup {
    if (text.none { it in "*_~`:" }) return InlineMarkup(emptyList(), emptyList())
    val spans = mutableListOf<InlineSpan>()
    val symbols = mutableListOf<IntRange>()
    // Found symbols are blanked out in `left`, so ** isn't also read as two *
    val left = StringBuilder(text)
    fun blank(range: IntRange) = range.forEach { left[it] = '\u0001' }

    fun find(pattern: Regex, style: InlineStyle, symbolLength: Int) {
        pattern.findAll(left.toString()).forEach { match ->
            val inner = match.range.first + symbolLength..match.range.last - symbolLength
            spans += InlineSpan(inner.first, inner.last + 1, style)
            listOf(match.range.first until inner.first, inner.last + 1..match.range.last).forEach {
                symbols += it
                blank(it)
            }
            if (style == InlineStyle.Code) blank(inner) // nothing inside code is formatted
        }
    }

    find(InlineCode, InlineStyle.Code, 1)
    InlineLink.findAll(left.toString()).forEach { match ->
        val label = match.groupValues[1]
        val start = match.range.first + 1
        spans += InlineSpan(start, start + label.length, InlineStyle.Link, match.groupValues[2])
        listOf(match.range.first until start, start + label.length..match.range.last).forEach {
            symbols += it
            blank(it)
        }
    }
    BareLink.findAll(left.toString()).forEach { match ->
        spans += InlineSpan(match.range.first, match.range.last + 1, InlineStyle.Link, match.value)
        blank(match.range)
    }
    find(Bold, InlineStyle.Bold, 2)
    find(Strike, InlineStyle.Strike, 2)
    find(Italic, InlineStyle.Italic, 1)
    return InlineMarkup(spans, symbols)
}

/** [text] as it reads, without Markdown symbols. */
fun plainInline(text: String): String {
    val hidden = inlineMarkup(text).symbols
    return if (hidden.isEmpty()) text else text.filterIndexed { i, _ -> hidden.none { i in it } }
}
