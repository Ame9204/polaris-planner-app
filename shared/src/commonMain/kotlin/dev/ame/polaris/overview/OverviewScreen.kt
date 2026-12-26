package dev.ame.polaris.overview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.ame.polaris.Page
import dev.ame.polaris.Palette
import dev.ame.polaris.calendar.EventDao
import dev.ame.polaris.data.SettingDao
import dev.ame.polaris.schedule.ScheduleDao
import dev.ame.polaris.sync.AccountDialog
import dev.ame.polaris.sync.SyncLine
import dev.ame.polaris.tasks.TaskDao
import dev.ame.polaris.ui.LocalBottomSpace
import dev.ame.polaris.ui.PagePadding
import dev.ame.polaris.ui.rememberCurrentTime
import dev.ame.polaris.util.longDate
import dev.ame.polaris.weather.WeatherBadge
import dev.ame.polaris.weather.WeatherSettingsDialog
import dev.ame.polaris.weather.WeatherViewModel

/**
 * Mostly empty sky. At the bottom: the one thing that matters now, and a few that come
 * after it. At the top: sync, and when [greeting] is on (tap the star) the greeting and weather.
 */
@Composable
fun OverviewScreen(
    eventDao: EventDao,
    taskDao: TaskDao,
    scheduleDao: ScheduleDao,
    settingDao: SettingDao,
    greeting: Boolean,
    onOpen: (Page) -> Unit,
    modifier: Modifier = Modifier,
    vm: OverviewViewModel = viewModel { OverviewViewModel(eventDao, taskDao, scheduleDao) },
    weatherVm: WeatherViewModel = viewModel { WeatherViewModel(settingDao) },
) {
    val state by vm.state.collectAsState()
    val weather by weatherVm.state.collectAsState()
    val now by rememberCurrentTime()
    var weatherDialog by remember { mutableStateOf(false) }
    var accountDialog by remember { mutableStateOf(false) }

    // Runs on open and again each time `now` ticks (every 30 s). It only actually
    // fetches when the saved weather is over 30 minutes old.
    LaunchedEffect(now) { weatherVm.refreshIfStale() }

    val headline = headline(state.blocks, state.today, now)
    val coming = comingUp(state.blocks, state.events, state.tasks, state.today, now)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = PagePadding, end = PagePadding, top = PagePadding, bottom = LocalBottomSpace.current),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Up to where the star is (it's at 72% of the width)
            Box(Modifier.fillMaxWidth(0.62f).heightIn(min = 40.dp)) {
                TopLines(
                    greeting,
                    date = longDate(state.today),
                    hello = greetingFor(now.hour, state.today),
                    weather = { WeatherBadge(weather, onClick = { weatherDialog = true }) },
                    onSyncClick = { accountDialog = true },
                )
            }

            val main: @Composable (Modifier) -> Unit = { m ->
                Column(m.clip(RoundedCornerShape(14.dp)).clickable { onOpen(Page.Schedule) }) {
                    if (!state.loaded) return@Column // don't say "nothing next" before we know
                    headline.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted) }
                    Text(headline.title, style = MaterialTheme.typography.headlineLarge, color = Palette.Text)
                }
            }
            val list: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    coming.forEachIndexed { index, item ->
                        ComingRow(item, bright = index == 0, onClick = { onOpen(item.page) })
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth().padding(top = 40.dp), verticalAlignment = Alignment.Bottom) {
                    main(Modifier.weight(1f))
                    Spacer(Modifier.width(32.dp))
                    list(Modifier.width(300.dp))
                }
            } else {
                Column(Modifier.padding(top = 40.dp)) {
                    main(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(20.dp))
                    list(Modifier.fillMaxWidth())
                }
            }
        }
    }

    if (accountDialog) {
        AccountDialog(onDismiss = { accountDialog = false })
    }

    if (weatherDialog) {
        WeatherSettingsDialog(
            state = weather,
            onSearch = weatherVm::search,
            onChoose = weatherVm::choosePlace,
            onUnit = weatherVm::setUnit,
            onDismiss = { weatherDialog = false },
        )
    }
}

/** Sync always shows; under it, the greeting and weather come and go. */
@Composable
private fun TopLines(
    shown: Boolean,
    date: String,
    hello: String,
    weather: @Composable () -> Unit,
    onSyncClick: () -> Unit,
) {
    Column {
        SyncLine(onOpenAccount = onSyncClick)
        AnimatedVisibility(shown, enter = fadeIn(tween(500)), exit = fadeOut(tween(1200))) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(date, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Text(hello, style = MaterialTheme.typography.titleLarge, color = Palette.Text)
                weather()
            }
        }
    }
}

/** One line of what's coming. The nearest one is a little brighter. Tap to open its page. */
@Composable
private fun ComingRow(item: ComingItem, bright: Boolean, onClick: () -> Unit) {
    val color = if (bright || item.urgent) Palette.Soft else Palette.Muted
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            item.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(item.whenLabel, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
