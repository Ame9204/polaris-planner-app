package dev.ame.polaris

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import dev.ame.polaris.calendar.CalendarScreen
import dev.ame.polaris.data.PolarisDatabase
import dev.ame.polaris.notes.NotesScreen
import dev.ame.polaris.overview.OverviewScreen
import dev.ame.polaris.schedule.ScheduleScreen
import dev.ame.polaris.sync.LocalSync
import dev.ame.polaris.sync.SyncManager
import dev.ame.polaris.tasks.TasksScreen
import dev.ame.polaris.ui.GlassNav
import dev.ame.polaris.ui.LocalBottomSpace
import dev.ame.polaris.ui.LocalUndo
import dev.ame.polaris.ui.NightSky
import dev.ame.polaris.ui.PolarisSnackbarHost
import dev.ame.polaris.ui.PolarisX
import dev.ame.polaris.ui.PolarisY
import dev.ame.polaris.ui.UndoController
import dev.ame.polaris.ui.captureInto
import kotlinx.coroutines.delay

/**
 * The whole app. Each platform opens the database and passes it in, plus its cloud
 * sync (null = no sync, e.g. in previews).
 */
@Composable
fun App(database: PolarisDatabase, sync: SyncManager? = null) {
    PolarisTheme {
        // Which tab is showing. Changing it redraws the parts of the UI that read it.
        var current by rememberSaveable { mutableStateOf(Page.Overview) }

        // The greeting and weather on Overview. They show for a moment when the app
        // opens, then fade into the empty sky; tapping the star brings them back.
        var greeting by rememberSaveable { mutableStateOf(true) }
        var greeted by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!greeted) {
                delay(6_000)
                if (!greeted) greeting = false
                greeted = true
            }
        }

        // The "Undo" bar, shared by every page
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val undo = remember { UndoController(snackbar, scope) }

        // A copy of the sky and the page, for the glass navigation to blur
        val behindGlass = rememberGraphicsLayer()

        CompositionLocalProvider(
            LocalUndo provides undo,
            LocalSync provides sync,
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 600.dp // desktop, tablet: navigation on the left
                val systemBottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
                // Pages scroll behind the bottom bar, and leave this much room so nothing ends under it
                val bottomSpace = if (wide) 24.dp else systemBottom + 100.dp

                Box(Modifier.fillMaxSize().captureInto(behindGlass).background(Palette.Background)) {
                    NightSky(current)
                    CompositionLocalProvider(LocalBottomSpace provides bottomSpace) {
                        PageContent(
                            current, database,
                            greeting = greeting,
                            onOpen = { current = it },
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                                .imePadding()
                                .padding(start = if (wide) 84.dp else 0.dp),
                        )
                    }
                }

                if (current == Page.Overview) {
                    // The star itself is drawn by NightSky; this is the part you can tap
                    Box(
                        Modifier
                            .offset(x = maxWidth * PolarisX - 28.dp, y = maxHeight * PolarisY - 28.dp)
                            .size(56.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = if (greeting) "Hide greeting and weather" else "Show greeting and weather",
                            ) {
                                greeted = true
                                greeting = !greeting
                            },
                    )
                }

                GlassNav(
                    current = current,
                    onSelect = { current = it },
                    behind = behindGlass,
                    vertical = wide,
                    modifier = if (wide) {
                        Modifier.align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                            .padding(start = 20.dp)
                    } else {
                        Modifier.align(Alignment.BottomCenter)
                            .padding(start = 24.dp, end = 24.dp, bottom = systemBottom + 16.dp)
                    },
                )
                PolarisSnackbarHost(
                    snackbar,
                    Modifier.align(Alignment.BottomCenter).imePadding()
                        .padding(bottom = if (wide) 16.dp else systemBottom + 80.dp),
                )
            }
        }
    }
}

@Composable
private fun PageContent(
    page: Page,
    database: PolarisDatabase,
    greeting: Boolean,
    onOpen: (Page) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A quick cross-fade when switching pages, instead of a hard cut.
    AnimatedContent(
        targetState = page,
        modifier = modifier,
        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(120)) },
        label = "page",
    ) { shown ->
        // No `else`: Kotlin forces every Page to be handled.
        when (shown) {
            Page.Overview -> OverviewScreen(
                database.eventDao(), database.taskDao(), database.scheduleDao(), database.settingDao(),
                greeting = greeting,
                onOpen = onOpen,
            )
            Page.Calendar -> CalendarScreen(database.eventDao(), database.taskDao())
            Page.Tasks -> TasksScreen(database.taskDao())
            Page.Schedule -> ScheduleScreen(database.scheduleDao(), database.eventDao())
            Page.Notes -> NotesScreen(database.noteDao(), database.noteFolderDao())
        }
    }
}
