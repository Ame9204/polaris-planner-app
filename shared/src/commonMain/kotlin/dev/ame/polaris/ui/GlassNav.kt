package dev.ame.polaris.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ame.polaris.Page
import dev.ame.polaris.Palette
import kotlinx.coroutines.launch

// ---------- Glass ----------

/** Also keeps a copy of everything drawn here in [layer], so [glass] can show it blurred. */
fun Modifier.captureInto(layer: GraphicsLayer): Modifier = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/**
 * Frosted glass: whatever [behind] shows at this spot, blurred, with a slight tint and a
 * light upper edge. [behind] must fill the window (see [captureInto]).
 * Android 11 and older can't blur, so there the glass is simply less see-through.
 */
@Composable
fun Modifier.glass(behind: GraphicsLayer, shape: Shape): Modifier {
    val blurred = rememberGraphicsLayer()
    val blurRadius = with(LocalDensity.current) { 14.dp.toPx() }
    val effect = remember(blurRadius) { BlurEffect(blurRadius, blurRadius, TileMode.Clamp) }
    val tint = Palette.Glass.copy(alpha = if (effect.isSupported()) 0.55f else 0.94f)
    var origin by remember { mutableStateOf(Offset.Zero) }

    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            blurred.renderEffect = effect
            blurred.record { translate(-origin.x, -origin.y) { drawLayer(behind) } }
            drawLayer(blurred)
            drawRect(tint)
        }
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))), shape)
}

// ---------- Navigation ----------

private val BarThickness = 60.dp
private val TabLength = 58.dp

/**
 * The floating glass bar with the five pages: along the bottom on a phone, down the left
 * side ([vertical]) on a wide window. A lighter pill glides to the page you pick, and you
 * can also drag it there.
 */
@Composable
fun GlassNav(
    current: Page,
    onSelect: (Page) -> Unit,
    behind: GraphicsLayer,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val count = Page.entries.size
    val latestOnSelect by rememberUpdatedState(onSelect)
    // Everything is measured in tabs: 0 = the first tab, 2.5 = halfway from the third to the fourth
    var dragged by remember { mutableStateOf<Float?>(null) }
    val target = dragged ?: current.ordinal.toFloat()

    // The pill's two ends move separately: the front one hurries ahead and the back one
    // catches up, so the pill stretches a little as it glides.
    val start = remember { Animatable(target) }
    val end = remember { Animatable(target + 1) }
    LaunchedEffect(target) {
        val forward = target > start.value
        val quick = spring<Float>(dampingRatio = 0.85f, stiffness = 700f)
        val slow = spring<Float>(dampingRatio = 0.85f, stiffness = 260f)
        launch { start.animateTo(target, if (forward) slow else quick) }
        launch { end.animateTo(target + 1, if (forward) quick else slow) }
    }

    val bar = modifier
        .then(
            if (vertical) Modifier.width(BarThickness).height(TabLength * count)
            else Modifier.widthIn(max = 380.dp).fillMaxWidth().height(BarThickness)
        )
        .glass(behind, CircleShape)
        .selectableGroup()
        .pointerInput(vertical) {
            fun tabAt(position: Offset): Float {
                val along = if (vertical) position.y / size.height else position.x / size.width
                return (along * count - 0.5f).coerceIn(0f, count - 1f)
            }
            detectDragGestures(
                onDragStart = { dragged = tabAt(it) },
                onDrag = { change, _ -> dragged = tabAt(change.position) },
                onDragEnd = {
                    dragged?.let { latestOnSelect(Page.entries[(it + 0.5f).toInt().coerceIn(0, count - 1)]) }
                    dragged = null
                },
                onDragCancel = { dragged = null },
            )
        }
        .padding(5.dp)
        .drawBehind {
            val tab = (if (vertical) size.height else size.width) / count
            val from = start.value * tab
            val length = (end.value - start.value) * tab
            val topLeft = if (vertical) Offset(0f, from) else Offset(from, 0f)
            val pill = if (vertical) Size(size.width, length) else Size(length, size.height)
            val radius = CornerRadius(minOf(pill.width, pill.height) / 2)
            drawRoundRect(Color.White.copy(alpha = 0.11f), topLeft, pill, radius)
            drawRoundRect(Color.White.copy(alpha = 0.16f), topLeft, pill, radius, style = Stroke(1.dp.toPx()))
        }

    if (vertical) {
        Column(bar) {
            Page.entries.forEach { NavTab(it, it == current, { onSelect(it) }, Modifier.weight(1f).fillMaxWidth()) }
        }
    } else {
        Row(bar) {
            Page.entries.forEach { NavTab(it, it == current, { onSelect(it) }, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@Composable
private fun NavTab(page: Page, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tint by animateColorAsState(if (selected) Palette.Text else Palette.Muted, label = "tab")
    Box(
        modifier.selectable(
            selected = selected,
            interactionSource = remember { MutableInteractionSource() },
            indication = null, // the gliding pill is the feedback
            role = Role.Tab,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(page.icon, contentDescription = page.label, tint = tint)
    }
}
