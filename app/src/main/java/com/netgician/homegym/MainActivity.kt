package com.netgician.homegym

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
    val rest = rememberRestRemaining()
    // Clears a notice for an update that's already installed, then checks GitHub once a day.
    LaunchedEffect(Unit) { Updates.onLaunch() }

    Scaffold(
        bottomBar = {
            Column {
                if (rest != null) RestBar(rest)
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
private fun RestBar(seconds: Int) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Rest ${Engine.mmss(seconds)}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { RestTimer.add(30) }) { Text("+30 s") }
            TextButton(onClick = { RestTimer.stop() }) { Text("Skip") }
        }
    }
}
