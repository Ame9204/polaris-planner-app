package dev.ame.polaris.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ame.polaris.Palette
import dev.ame.polaris.ui.PolarisIcons
import dev.ame.polaris.ui.holdToDelete
import kotlinx.coroutines.delay

// The note editor's screen side. What the keys and buttons do is in NoteDocument.

private val Line = Color.White.copy(alpha = 0.13f)
private val Patch = Color.White.copy(alpha = 0.05f)

// ---------- The note ----------

/** The note's blocks, ready to type in. [bottomSpace] keeps the last line clear of what's below. */
@Composable
fun NoteBlocks(doc: NoteDocument, bottomSpace: Dp, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    val numbers = remember(doc.blocks) { listNumbers(doc.blocks) }

    // The cursor can move to a line that's scrolled out of sight (e.g. Enter on the last visible one)
    val request = doc.request
    LaunchedEffect(request) {
        val index = doc.blocks.indexOfFirst { it.id == request?.spot?.block }
        val seen = list.layoutInfo
        if (index >= 0 && seen.visibleItemsInfo.isNotEmpty() && seen.visibleItemsInfo.none { it.index == index }) {
            val height = seen.viewportEndOffset - seen.viewportStartOffset
            val below = index > seen.visibleItemsInfo.last().index
            list.scrollToItem(index, if (below) -(height * 0.7f).toInt() else 0)
        }
    }

    LazyColumn(modifier, list) {
        items(doc.blocks, key = { it.id }) { block ->
            BlockRow(doc, block, numbers[block.id])
        }
        item(key = "end") {
            // Tapping the empty space below carries on writing
            Box(
                Modifier.fillMaxWidth().height(bottomSpace.coerceAtLeast(160.dp)).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Write at the end",
                    onClick = doc::writeAtEnd,
                ),
            )
        }
    }
}

@Composable
private fun BlockRow(doc: NoteDocument, block: Block, number: Int?) {
    val type = MaterialTheme.typography
    val spot = Spot(block.id)
    val body = type.bodyLarge.copy(color = Palette.Text)

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        when (block.kind) {
            BlockKind.Text -> LiveText(
                doc, spot, block.text, body, Modifier.fillMaxWidth().padding(vertical = 3.dp),
                placeholder = if (doc.blocks.size == 1) "Start writing" else null,
            )

            BlockKind.Heading -> LiveText(
                doc, spot, block.text,
                when (block.level) {
                    1 -> type.headlineMedium
                    2 -> type.headlineSmall
                    else -> type.titleMedium
                }.copy(color = Palette.Text, fontWeight = FontWeight.SemiBold),
                Modifier.fillMaxWidth().padding(top = if (block.level <= 2) 14.dp else 10.dp, bottom = 4.dp),
                placeholder = "Heading",
            )

            BlockKind.Bullet, BlockKind.Number, BlockKind.Check -> Row(Modifier.padding(start = 24.dp * block.indent)) {
                Box(Modifier.width(30.dp).height(29.dp), contentAlignment = Alignment.CenterStart) {
                    when (block.kind) {
                        BlockKind.Check -> NoteCheck(block.checked, block.text) { doc.toggleChecked(block.id) }
                        BlockKind.Number -> Text("$number.", style = body, color = Palette.Soft, maxLines = 1, softWrap = false)
                        else -> Canvas(Modifier.padding(start = 6.dp).size(6.dp)) {
                            // Filled, then a ring, then filled again as lists nest
                            if (block.indent % 2 == 0) drawCircle(Palette.Soft)
                            else drawCircle(Palette.Soft, radius = size.minDimension / 2 - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                        }
                    }
                }
                val ticked = block.kind == BlockKind.Check && block.checked
                LiveText(
                    doc, spot, block.text,
                    if (ticked) body.copy(color = Palette.Done, textDecoration = TextDecoration.LineThrough) else body,
                    Modifier.weight(1f).padding(vertical = 3.dp),
                )
            }

            BlockKind.Quote -> LiveText(
                doc, spot, block.text, body.copy(color = Palette.Soft, fontStyle = FontStyle.Italic),
                Modifier.fillMaxWidth()
                    .drawBehind { drawRect(Palette.Muted, size = Size(2.dp.toPx(), size.height)) }
                    .padding(start = 16.dp, top = 3.dp, bottom = 3.dp),
            )

            BlockKind.Code -> LiveText(
                doc, spot, block.text, type.bodyMedium.copy(color = Palette.Soft, fontFamily = FontFamily.Monospace),
                Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    .background(Patch, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                placeholder = "Code",
                plain = true,
            )

            BlockKind.Divider -> Box(
                Modifier.fillMaxWidth().height(29.dp).holdToDelete({ doc.remove(block.id) }),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.fillMaxWidth().height(1.dp).background(Line)) }

            BlockKind.Table -> TableBlock(doc, block)
        }
    }
}

/** A small square that fills with a tick. */
@Composable
private fun NoteCheck(checked: Boolean, label: String, onToggle: () -> Unit) {
    Box(
        Modifier.width(30.dp).fillMaxHeight()
            .focusProperties { canFocus = false } // ticking keeps the keyboard as it is
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.size(17.dp)) {
            val corner = CornerRadius(5.dp.toPx())
            if (checked) {
                drawRoundRect(Palette.Done, cornerRadius = corner)
                val tick = Path().apply {
                    moveTo(size.width * 0.26f, size.height * 0.52f)
                    lineTo(size.width * 0.43f, size.height * 0.69f)
                    lineTo(size.width * 0.75f, size.height * 0.33f)
                }
                drawPath(tick, Palette.Background, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            } else {
                val line = 1.3.dp.toPx()
                drawRoundRect(
                    Palette.Soft, Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
                    corner, style = Stroke(line),
                )
            }
        }
    }
}

@Composable
private fun TableBlock(doc: NoteDocument, block: Block) {
    val table = block.table ?: return
    val style = MaterialTheme.typography.bodyMedium.copy(color = Palette.Text)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        // Columns share the width; when they'd get too narrow, the table scrolls sideways instead
        val column = maxOf(maxWidth / table.columns, 112.dp)
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            table.rows.forEachIndexed { r, row ->
                Row(
                    Modifier.height(IntrinsicSize.Min).width(column * table.columns).drawBehind {
                        val y = size.height - 0.5.dp.toPx()
                        drawLine(if (r == 0) Palette.Muted else Line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    },
                ) {
                    row.forEachIndexed { c, cell ->
                        val spot = Spot(block.id, r, c)
                        LiveText(
                            doc, spot, cell,
                            if (r == 0) style.copy(fontWeight = FontWeight.SemiBold) else style,
                            Modifier.width(column).fillMaxHeight()
                                .background(if (doc.active == spot) Patch else Color.Transparent, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------- One field ----------

/**
 * The text of one block or cell. While you're in it, Markdown symbols show dimly; otherwise
 * they're hidden and only the formatting is left. [plain] turns that off (code).
 *
 * The field's own text starts with one hidden space. Phone keyboards don't report Backspace at
 * the start of a field, but we can see that space disappear.
 */
@Composable
private fun LiveText(
    doc: NoteDocument,
    spot: Spot,
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    plain: Boolean = false,
) {
    var field by remember { mutableStateOf(TextFieldValue(" $text", TextRange(1))) }
    // The text can also change from outside: undo, a toolbar button, a shortcut like "- "
    val shown = if (field.text == " $text") field else TextFieldValue(" $text", field.selection.within(1, text.length + 1))
    val focus = remember { FocusRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val editing = doc.active == spot && doc.hasFocus
    val look = remember(editing, plain) { MarkdownLook(showSymbols = editing, plain) }

    val request = doc.request?.takeIf { it.spot == spot }
    LaunchedEffect(request) {
        if (request != null && !request.done) {
            field = TextFieldValue(" ${doc.textAt(spot)}", TextRange(request.selection.start + 1, request.selection.end + 1))
            focus.requestFocus()
            request.done = true
        }
    }

    // Android can report one key press twice before the screen redraws. Harmless while typing, but
    // Enter and Backspace change the blocks, so the repeat is ignored until the next redraw.
    val handled = remember { arrayOf<String?>(null) }
    var redraws by remember { mutableStateOf(0) }
    key(redraws) { SideEffect { handled[0] = null } }

    BasicTextField(
        value = shown,
        onValueChange = change@{ new ->
            if (new.text == handled[0]) return@change
            if (!plain && (new.text == text || '\n' in new.text)) {
                handled[0] = new.text
                redraws++
            }
            // Only the hidden space went (not a real space right after it)
            if (new.text == text && !(text.startsWith(" ") && shown.selection.end > 1)) {
                doc.backspaceAtStart(spot)
            } else {
                val kept = if (new.text.startsWith(" ")) new else {
                    new.copy(text = " ${new.text}", selection = TextRange(new.selection.start + 1, new.selection.end + 1), composition = null)
                }
                field = kept.copy(selection = kept.selection.within(1, kept.text.length))
                doc.focused(spot)
                doc.type(spot, kept.text.drop(1), TextRange(field.selection.start - 1, field.selection.end - 1))
            }
        },
        modifier = modifier
            .focusRequester(focus)
            .onFocusChanged {
                if (it.isFocused) {
                    doc.focused(spot)
                    doc.select(spot, TextRange(field.selection.start - 1, field.selection.end - 1).within(0, doc.textAt(spot).length))
                } else {
                    doc.unfocused(spot)
                }
            }
            .onPreviewKeyEvent { handleKey(it, doc, spot, shown, layout, look) },
        textStyle = style,
        cursorBrush = SolidColor(Palette.Text),
        keyboardOptions = if (plain) KeyboardOptions(autoCorrectEnabled = false) else KeyboardOptions(KeyboardCapitalization.Sentences),
        visualTransformation = look,
        onTextLayout = { layout = it },
        decorationBox = { inner ->
            Box {
                if (text.isEmpty() && placeholder != null) Text(placeholder, style = style, color = Palette.Muted)
                inner()
            }
        },
    )
}

private fun TextRange.within(low: Int, high: Int) = TextRange(start.coerceIn(low, high), end.coerceIn(low, high))

/** Keys that work across blocks (a text field on its own can't leave itself). True = handled. */
private fun handleKey(event: KeyEvent, doc: NoteDocument, spot: Spot, value: TextFieldValue, layout: TextLayoutResult?, look: MarkdownLook): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val cursor = value.selection.end
    val atStart = value.selection.collapsed && cursor <= 1
    val atEnd = value.selection.collapsed && cursor == value.text.length
    val line = layout?.takeIf { !event.isShiftPressed }?.let {
        val shownAt = look.filter(value.annotatedString).offsetMapping.originalToTransformed(cursor)
        it.getLineForOffset(shownAt.coerceAtMost(it.layoutInput.text.length))
    }

    if (event.isCtrlPressed || event.isMetaPressed) {
        when (event.key) {
            Key.Z -> if (event.isShiftPressed) doc.redo() else doc.undo()
            Key.Y -> doc.redo()
            Key.B -> doc.wrap("**")
            Key.I -> doc.wrap("*")
            else -> return false
        }
        return true
    }
    when (event.key) {
        Key.Tab -> when {
            spot.row >= 0 -> doc.nextCell(spot, if (event.isShiftPressed) -1 else +1)
            doc.activeBlock?.isList == true -> doc.indent(if (event.isShiftPressed) -1 else +1)
            else -> return false
        }
        Key.Backspace -> if (atStart) doc.backspaceAtStart(spot) else return false
        Key.Delete -> if (atEnd) doc.deleteAtEnd(spot) else return false
        Key.DirectionUp -> if (line == 0) doc.leave(spot, -1) else return false
        Key.DirectionDown -> if (line != null && line == layout.lineCount - 1) doc.leave(spot, +1) else return false
        else -> return false
    }
    return true
}

/** Draws bold, italic, links and so on, and hides (or dims) the symbols that make them. */
private class MarkdownLook(private val showSymbols: Boolean, private val plain: Boolean) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val markup = if (plain) InlineMarkup(emptyList(), emptyList()) else inlineMarkup(raw)
        // Which characters are drawn. Never the first: that's the hidden space.
        val drawn = raw.indices.filter { i -> i > 0 && (showSymbols || markup.symbols.none { i in it }) }.toIntArray()

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val at = drawn.asList().binarySearch(offset)
                return if (at >= 0) at else -at - 1
            }
            override fun transformedToOriginal(offset: Int): Int = drawn.getOrElse(offset) { raw.length }.coerceAtMost(raw.length)
        }

        val result = AnnotatedString.Builder(String(CharArray(drawn.size) { raw[drawn[it]] }))
        markup.spans.forEach { span ->
            val look = when (span.style) {
                InlineStyle.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
                InlineStyle.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
                InlineStyle.Strike -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                InlineStyle.Code -> SpanStyle(fontFamily = FontFamily.Monospace, background = Line)
                InlineStyle.Link -> SpanStyle(textDecoration = TextDecoration.Underline)
            }
            result.addStyle(look, mapping.originalToTransformed(span.start), mapping.originalToTransformed(span.end))
        }
        if (showSymbols) markup.symbols.forEach {
            result.addStyle(SpanStyle(color = Palette.Done), mapping.originalToTransformed(it.first), mapping.originalToTransformed(it.last + 1))
        }
        return TransformedText(result.toAnnotatedString(), mapping)
    }
}

// ---------- Toolbar ----------

/** Puts the cursor back in the note after a button is used (see NoteDocument.resume). */
private val LocalResume = staticCompositionLocalOf { {} }

/** Formatting for the current line, or rows and columns while the cursor is in a table. */
@Composable
fun NoteToolbar(doc: NoteDocument, modifier: Modifier = Modifier) {
    val block = doc.activeBlock ?: return
    val links = LocalUriHandler.current
    val scroll = rememberScrollState()
    CompositionLocalProvider(LocalResume provides doc::resume) {
        Row(
            modifier
                .clip(CircleShape)
                .background(Palette.Glass)
                .border(1.dp, Line, CircleShape)
                .focusProperties { canFocus = false } // so tapping a button doesn't close the keyboard
                .pointerInput(scroll) {
                    // An ordinary mouse wheel scrolls it sideways, for when the window is narrow
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) scroll.dispatchRawDelta(event.changes.first().scrollDelta.y * 48.dp.toPx())
                        }
                    }
                }
                .horizontalScroll(scroll)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            doc.linkAtCursor()?.let { url -> Tool("Open link", onClick = { runCatching { links.openUri(url) } }) { ToolText("Open link") } }

            if (block.table != null) {
                Tool("Add row", onClick = doc::addRow) { ToolText("+ Row") }
                Tool("Add column", onClick = doc::addColumn) { ToolText("+ Column") }
                HoldTool("Delete row", doc::deleteRow)
                HoldTool("Delete column", doc::deleteColumn)
                HoldTool("Delete table", doc::deleteTable)
                InlineTools(doc)
                UndoTools(doc)
                return@Row
            }

            fun tool(kind: BlockKind) = block.kind == kind
            IconTool(PolarisIcons.CheckBox, "Checkbox", tool(BlockKind.Check)) { doc.toggleKind(BlockKind.Check) }
            IconTool(PolarisIcons.Bullets, "Bullet points", tool(BlockKind.Bullet)) { doc.toggleKind(BlockKind.Bullet) }
            Tool("Numbered list", tool(BlockKind.Number), onClick = { doc.toggleKind(BlockKind.Number) }) { ToolText("1.") }
            IconTool(PolarisIcons.Table, "Table", onClick = doc::insertTable)
            Tool("Heading", tool(BlockKind.Heading), onClick = doc::cycleHeading) {
                Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) { ToolText(if (block.kind == BlockKind.Heading) "H${block.level}" else "H") }
            }
            // Buttons that don't apply are dimmed, not removed, so the others stay where they are
            InlineTools(doc, enabled = block.kind != BlockKind.Code)
            IconTool(PolarisIcons.Indent, "Nest deeper", enabled = block.isList) { doc.indent(+1) }
            IconTool(PolarisIcons.Indent, "Nest less", enabled = block.isList, mirrored = true) { doc.indent(-1) }
            IconTool(PolarisIcons.ChevronRight, "Move line up", rotation = -90f) { doc.move(-1) }
            IconTool(PolarisIcons.ChevronRight, "Move line down", rotation = 90f) { doc.move(+1) }
            Tool("Quote", tool(BlockKind.Quote), onClick = { doc.toggleKind(BlockKind.Quote) }) { ToolText("“ ”") }
            Tool("Code", tool(BlockKind.Code), onClick = { doc.toggleKind(BlockKind.Code) }) { ToolText("</>") }
            Tool("Divider", onClick = doc::insertDivider) { ToolText("—") }
            UndoTools(doc)
        }    }
}

@Composable
private fun InlineTools(doc: NoteDocument, enabled: Boolean = true) {
    Tool("Bold", enabled = enabled, onClick = { doc.wrap("**") }) { ToolText("B", SpanStyle(fontWeight = FontWeight.Bold), enabled) }
    Tool("Italic", enabled = enabled, onClick = { doc.wrap("*") }) { ToolText("I", SpanStyle(fontStyle = FontStyle.Italic), enabled) }
    Tool("Cross out", enabled = enabled, onClick = { doc.wrap("~~") }) { ToolText("S", SpanStyle(textDecoration = TextDecoration.LineThrough), enabled) }
}

@Composable
private fun UndoTools(doc: NoteDocument) {
    IconTool(PolarisIcons.Undo, "Undo", enabled = doc.canUndo, onClick = doc::undo)
    IconTool(PolarisIcons.Undo, "Redo", enabled = doc.canRedo, mirrored = true, onClick = doc::redo)
}

@Composable
private fun Tool(description: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val resume = LocalResume.current
    Row(
        Modifier
            .padding(vertical = 4.dp)
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (selected) Line else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button) {
                onClick()
                resume()
            }
            .semantics { contentDescription = if (selected) "$description, on" else description }
            .padding(PaddingValues(horizontal = 11.dp)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun IconTool(
    icon: ImageVector,
    description: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    mirrored: Boolean = false,
    rotation: Float = 0f,
    onClick: () -> Unit,
) {
    Tool(description, selected, enabled, onClick) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) Palette.Soft else Palette.FaintStar,
            modifier = Modifier.size(20.dp).graphicsLayer {
                scaleX = if (mirrored) -1f else 1f
                rotationZ = rotation
            },
        )
    }
}

@Composable
private fun ToolText(text: String, style: SpanStyle = SpanStyle(), enabled: Boolean = true) {
    Text(AnnotatedString(text, style), style = MaterialTheme.typography.labelLarge, color = if (enabled) Palette.Soft else Palette.FaintStar, maxLines = 1)
}

/**
 * Deleting takes a hold, like everywhere else in the app. A quick tap says so on the button
 * itself; the usual message at the bottom would cover the toolbar.
 */
@Composable
private fun HoldTool(text: String, onDelete: () -> Unit) {
    val resume = LocalResume.current
    var taps by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            hint = true
            delay(1_500)
            hint = false
        }
    }
    Box(
        Modifier.padding(vertical = 4.dp).height(40.dp)
            .holdToDelete(onDelete, CircleShape, onClick = { taps++; resume() })
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Still there while the hint shows, so the button keeps its size
        Box(Modifier.graphicsLayer { alpha = if (hint) 0f else 1f }) { ToolText(text) }
        if (hint) ToolText("Hold it")
    }
}
