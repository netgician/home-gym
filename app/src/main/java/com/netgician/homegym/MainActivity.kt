package com.netgician.homegym

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netgician.homegym.ui.GuideScreen
import com.netgician.homegym.ui.HistoryScreen
import com.netgician.homegym.ui.HomeGymTheme
import com.netgician.homegym.ui.LiftsScreen
import com.netgician.homegym.ui.TodayScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HomeGymTheme {
                AppRoot()
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Home),
    LIFTS("Lifts", Icons.Filled.Star),
    HISTORY("History", Icons.Filled.DateRange),
    GUIDE("Guide", Icons.Filled.Info),
}

@Composable
private fun AppRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val state by Store.state.collectAsState()
    val running by Timers.running.collectAsState()
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(Timers.now()) }
    // While a timer runs and the app is open, move it along here too (the alarm does it
    // when the phone is locked). catchUp only acts on phases that are over.
    LaunchedEffect(running != null) {
        while (Timers.running.value != null) {
            now = Timers.now()
            Timers.catchUp(context, now)
            delay(200)
        }
    }
    // Clears a notice for an update that's already installed, then checks GitHub once a day.
    LaunchedEffect(Unit) { Updates.onLaunch() }

    Scaffold(
        bottomBar = {
            Column {
                running?.let { TimerBar(it, now) }
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when (tab) {
                Tab.TODAY -> TodayScreen(state)
                Tab.LIFTS -> LiftsScreen(state)
                Tab.HISTORY -> HistoryScreen(state)
                Tab.GUIDE -> GuideScreen(state)
            }
        }
    }
}

@Composable
private fun TimerBar(rt: RunningTimer, now: Long) {
    val context = LocalContext.current
    val left = rt.remainingMs(now)
    val total = rt.phase.seconds * 1000L
    val rest = rt.spec.kind == TimerKind.REST
    Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    if (!rest) {
                        Text(rt.spec.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    Text(rt.phase.label, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                }
                Text(
                    text = Engine.mmss(((left + 999) / 1000).toInt()),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            LinearProgressIndicator(
                progress = { if (total > 0) 1f - left.toFloat() / total else 1f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, end = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (rest) {
                    TextButton(onClick = { Timers.addTime(context, 30) }) { Text("+30 s") }
                    TextButton(onClick = { Timers.stop(context) }) { Text("Skip") }
                } else {
                    TextButton(onClick = { Timers.skip(context) }) { Text("Next") }
                    TextButton(onClick = { Timers.stop(context) }) { Text("Stop") }
                }
            }
        }
    }
}
