package dev.ame.polaris.weather

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.ame.polaris.util.hhmm
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import dev.ame.polaris.Palette
import dev.ame.polaris.ui.BrightButton

/** The weather on Overview, in one or two quiet lines. Tap it to change the place or unit. */
@Composable
fun WeatherBadge(state: WeatherUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val place = state.place
    val weather = state.weather
    val text = when {
        place == null -> "Set weather location"
        weather == null -> if (state.refreshing) "Loading weather…" else "Weather unavailable"
        else -> buildString {
            append("${degrees(weather.temperature)} ${condition(weather.code, weather.isDay).description}, ${place.name}")
            if (weather.high != null && weather.low != null) {
                append("\nHigh ${degrees(weather.high)}, low ${degrees(weather.low)}")
            }
            // Offline: say how old the weather is, so it isn't mistaken for live.
            if (state.offline) append("\nOffline, from ${timeOf(weather.fetchedAt)}")
        }
    }
    Text(
        text,
        modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = Palette.Soft,
    )
}

private fun timeOf(millis: Long): String =
    hhmm(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault()).time)

/** Pick a city and °C/°F. */
@Composable
fun WeatherSettingsDialog(
    state: WeatherUiState,
    onSearch: (String) -> Unit,
    onChoose: (Place) -> Unit,
    onUnit: (TempUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weather") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    state.place?.let { "Showing: ${it.label}" } ?: "Search for your city.",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("City") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                        modifier = Modifier.weight(1f),
                    )
                    BrightButton(onClick = { onSearch(query) }, enabled = query.trim().length >= 2 && !state.searching) {
                        Text(if (state.searching) "…" else "Search")
                    }
                }

                state.searchMessage?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }

                if (state.results.isNotEmpty()) {
                    LazyColumn(Modifier.heightIn(max = 240.dp)) {
                        items(state.results) { place ->
                            Text(
                                place.label,
                                color = colors.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onChoose(place) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TempUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = state.unit == unit,
                            onClick = { onUnit(unit) },
                            label = { Text(unit.symbol) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
