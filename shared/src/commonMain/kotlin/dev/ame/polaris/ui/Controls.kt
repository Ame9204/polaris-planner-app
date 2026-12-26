package dev.ame.polaris.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.ame.polaris.Palette

// Buttons and controls. There's no colour to lean on, so brightness does the work.

/** Marks something as selected: a barely lighter patch of sky. */
fun Modifier.softSelection(selected: Boolean): Modifier =
    if (selected) background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp)) else this

/** Lets an element reach [amount] past its space on the left and right, without moving its neighbours. */
fun Modifier.layoutOutset(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout(placeable.width - 2 * extra, placeable.height) { placeable.place(-extra, 0) }
}

/** A page's main action: bright text, no box. */
@Composable
fun BrightButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Text),
        content = content,
    )
}

/** The bright "+" that adds something to a page. */
@Composable
fun AddButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(PolarisIcons.Add, contentDescription = description, tint = if (enabled) Palette.Text else Palette.Muted)
    }
}

/** A word you can pick, like Day / Week: the picked one is bright. */
@Composable
fun WordTab(text: String, selected: Boolean, onClick: () -> Unit) {
    val color by animateColorAsState(if (selected) Palette.Text else Palette.Muted, label = "word")
    TextButton(onClick = onClick, modifier = Modifier.semantics { this.contentDescription = if (selected) "$text, selected" else text }) {
        Text(text, color = color)
    }
}

/** A task's checkbox: an empty ring that shrinks to a faint star-like dot when it's done. */
@Composable
fun StarCheck(checked: Boolean, onToggle: () -> Unit, label: String, modifier: Modifier = Modifier, color: Color = Palette.Text) {
    val done by animateFloatAsState(if (checked) 1f else 0f, label = "done")
    Box(
        modifier
            .size(40.dp)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val ring = 6.dp.toPx()
            val dot = 2.5.dp.toPx()
            drawCircle(color.copy(alpha = color.alpha * (1 - done)), radius = ring + (dot - ring) * done, style = Stroke(1.3.dp.toPx()))
            drawCircle(Palette.Done.copy(alpha = done), radius = dot)
        }
    }
}

/** A text field with no box or underline: just the words on the sky. */
@Composable
fun plainFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedPlaceholderColor = Palette.Muted,
    unfocusedPlaceholderColor = Palette.Muted,
)
