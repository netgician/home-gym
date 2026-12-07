package com.netgician.homegym.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.netgician.homegym.BuildConfig
import com.netgician.homegym.GymState
import com.netgician.homegym.UpdateUi
import com.netgician.homegym.Updates
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val checkedDate = DateTimeFormatter.ofPattern("MMM d, h:mm a")

@Composable
private fun Progress(ui: UpdateUi) {
    ui.progress?.let { p ->
        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
    }
    ui.status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

/** On the Today tab, only while a newer version than the installed one exists. */
@Composable
fun UpdateBanner(state: GymState) {
    // Worked out from the installed version every time, so it disappears once the update is in.
    val offer = Updates.available(state) ?: return
    val ui by Updates.ui.collectAsState()
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Version ${offer.name} is ready to install.", style = MaterialTheme.typography.titleSmall)
            Progress(ui)
            Button(onClick = { Updates.install(context, offer) }, enabled = !ui.busy) {
                Text("Install update")
            }
        }
    }
}

/** On the Guide tab: the installed version and a manual check. */
@Composable
fun UpdateSection(state: GymState) {
    val ui by Updates.ui.collectAsState()
    val offer = Updates.available(state)
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("App updates")
        Text("This is version ${BuildConfig.VERSION_NAME}.", style = MaterialTheme.typography.bodyMedium)
        if (state.lastUpdateCheck > 0) {
            val at = Instant.ofEpochMilli(state.lastUpdateCheck).atZone(ZoneId.systemDefault()).format(checkedDate)
            Text(
                "Last checked $at. The app checks once a day when you're online.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Progress(ui)
        if (offer != null) {
            Button(onClick = { Updates.install(context, offer) }, enabled = !ui.busy) {
                Text("Install version ${offer.name}")
            }
        }
        OutlinedButton(onClick = { Updates.check() }, enabled = !ui.busy) {
            Text("Check for updates")
        }
    }
}
