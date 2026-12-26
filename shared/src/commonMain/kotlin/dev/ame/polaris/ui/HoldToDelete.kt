package dev.ame.polaris.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

/** A press shorter than this is an ordinary tap; after it, the fill starts. */
private const val TapMillis = 200L

/** How long the fill takes. Let go before it's full and nothing happens. */
private const val FillMillis = 700

/**
 * Press and hold to delete, instead of an "are you sure?" pop-up: a light fill crosses the
 * item while its content fades, and when it's full, [onDelete] runs. A normal tap does
 * [onClick]. Scrolling away or letting go early cancels.
 */
@Composable
fun Modifier.holdToDelete(
    onDelete: () -> Unit,
    shape: Shape = RoundedCornerShape(14.dp),
    onClick: () -> Unit = {},
): Modifier {
    val presses = remember { MutableInteractionSource() }
    val fill = remember { Animatable(0f) }
    var deleted by remember { mutableStateOf(false) }
    val latestOnDelete by rememberUpdatedState(onDelete)
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(presses) {
        // collectLatest: letting go cancels a fill that's still running
        presses.interactions.filterIsInstance<PressInteraction>().collectLatest { press ->
            if (press is PressInteraction.Press) {
                deleted = false
                delay(TapMillis)
                fill.animateTo(1f, tween(FillMillis, easing = LinearEasing))
                deleted = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                latestOnDelete()
                fill.snapTo(0f)
            } else {
                fill.animateTo(0f, tween(180))
            }
        }
    }

    return this
        .clip(shape)
        .drawBehind {
            if (fill.value > 0f) drawRect(Color.White.copy(alpha = 0.13f), size = Size(size.width * fill.value, size.height))
        }
        .clickable(interactionSource = presses, indication = null) {
            // Letting go of a hold isn't a tap (a slightly slow tap still is)
            if (!deleted && fill.value < 0.3f) onClick()
        }
        // So screen readers can delete too
        .semantics { onLongClick("Delete") { latestOnDelete(); true } }
        .graphicsLayer { alpha = 1f - 0.6f * fill.value }
}

/** A "Hold to delete" button, for dialogs. */
@Composable
fun HoldToDeleteButton(onDelete: () -> Unit, modifier: Modifier = Modifier, text: String = "Hold to delete") {
    Box(
        modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .holdToDelete(onDelete, CircleShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** The bin icon, held to delete. A quick tap explains what to do. */
@Composable
fun HoldToDeleteIcon(description: String, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val messages = LocalUndo.current
    Box(
        modifier.size(48.dp).holdToDelete(onDelete, CircleShape, onClick = { messages.hint("Hold to delete") }),
        contentAlignment = Alignment.Center,
    ) {
        Icon(PolarisIcons.Delete, contentDescription = description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
