package dev.ame.polaris.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.ame.polaris.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// Small pieces every page uses, so all pages look and behave the same.

/** Space around each page's content. */
val PagePadding = 24.dp

/** Lists and text don't stretch wider than this on big screens; long lines are tiring to read. */
val ReadableWidth = 720.dp

/**
 * How much room a page leaves at the bottom of its lists, so the last item can scroll
 * clear of the glass navigation. App() sets it.
 */
val LocalBottomSpace = compositionLocalOf { 0.dp }

/** The top of a page: its name, a quiet subtitle (e.g. the date), and buttons on the right. */
@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // A little lower than the edge, clear of the star in the corner
    Row(modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        actions()
    }
}

/** "Today ‹ ›" for moving between days, weeks or months. */
@Composable
fun DateArrows(onToday: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onToday) { Text("Today") }
        IconButton(onClick = onPrevious) { Icon(PolarisIcons.ChevronLeft, contentDescription = "Previous") }
        IconButton(onClick = onNext) { Icon(PolarisIcons.ChevronRight, contentDescription = "Next") }
    }
}

/** A small icon button in the quiet grey used for secondary actions like delete. */
@Composable
fun QuietIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What a page shows when it has nothing yet: a line saying so, and a hint what to do. */
@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(vertical = 24.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Soft)
        Spacer(Modifier.height(4.dp))
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

// ---------- Undo ----------

/**
 * Shows "Task deleted · Undo" at the bottom of the screen. Things are deleted by holding
 * them (see HoldToDelete.kt), not through "are you sure?" dialogs, and Undo puts them back.
 */
class UndoController(private val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun offer(message: String, undo: () -> Unit) {
        scope.launch {
            host.currentSnackbarData?.dismiss() // only one at a time
            val result = host.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    /** A short message with nothing to undo. */
    fun hint(message: String) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(message)
        }
    }
}

/**
 * Lets any screen reach the app's UndoController without passing it through every function.
 * App() provides it; screens use `LocalUndo.current.offer(...)`.
 */
val LocalUndo = staticCompositionLocalOf<UndoController> { error("UndoController not provided") }

/** Where the Undo bar appears, styled to match the app. */
@Composable
fun PolarisSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier) { data ->
        Snackbar(
            data,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(20.dp),
        )
    }
}
