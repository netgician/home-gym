package com.netgician.homegym.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netgician.homegym.GymState
import com.netgician.homegym.Program
import com.netgician.homegym.Store
import com.netgician.homegym.TimerPlans
import com.netgician.homegym.Timers

private class GuideSection(val title: String, val lines: List<String>)

private val sections = listOf(
    GuideSection(
        "Your week",
        listOf(
            "Mon: Day 1, Lower A (squat) · Barn",
            "Tue: Day 2, Upper A (bench) · Barn",
            "Wed: Day 3, Conditioning · House",
            "Thu: Day 4, Lower B (deadlift) · Barn",
            "Fri: Day 5, Upper B (overhead press) · Barn",
            "Sat: Day 6, Kettlebell circuit · House",
            "Sun: rest, or an easy walk.",
            "Days can slide around your week. Miss one and the app picks up where you left off.",
        ),
    ),
    GuideSection(
        "Using the app",
        listOf(
            "Tap a set circle when you finish the set: it fills in the target reps. Tap again to take a rep off. Press and hold to type the reps.",
            "Logging a set starts the rest timer. Tap Rest on any card to start it yourself, +30 s to add time, or Skip.",
            "Timed exercises have their own timers: Start on the side plank times both sides, ticks off the set and starts your rest; Day 3's intervals buzz at every switch and tick off each round; warm-ups and cool-downs count down; and the circuit has a stopwatch for your total time.",
            "Timers keep going with the screen off: the phone buzzes when it's time, the same way an alarm does. With notifications on, the time left also shows on the lock screen, and the alarm icon shows in the status bar while a timer runs.",
            "Cards show what to load. Use − and + if you load something else; the app goes by what you log.",
            "Tap Finish workout when you're done. The app works out next time's weights and shows them.",
            "Weights are in pounds on a 45 lb bar. The screen stays on while the Today tab is open.",
        ),
    ),
    GuideSection(
        "Barn sessions",
        listOf(
            "Warm-up, 5 min: 1 min jumping jacks, 10 bodyweight squats, 10 push-ups, 30 s dead hang. Then build up to your working weight: bar × 10, about 50% × 5, 70% × 3, 85% × 1. While your weights are under about 135 lb, one lighter set is plenty.",
            "Main lift: heavy, 2–3 min rest. Stop each set with 1–2 good reps left.",
            "Second lift: 90 s rest.",
            "Supersets (3a, 3b, 3c): go straight from one to the next, then rest.",
            "Short on time? Do the warm-up, main lift and second lift, and skip the rest.",
        ),
    ),
    GuideSection(
        "Easing back in (about 8 weeks)",
        listOf(
            "Start with the empty bar on squat, bench and press, and 135 on deadlift.",
            "After each main lift, pick how it moved. Easy: +20 lb on squat and deadlift, +10 on bench and press. Solid: +10 and +5. Hard: that lift moves to the regular plan.",
            "Squat and bench come up twice a week: Day 4 swaps front squat for back squat, and Day 5 swaps incline for flat bench.",
            "First 2 weeks: 3 sets on the main lifts, 2 on everything else, an easy jog on Wednesday, and a walk instead of Saturday's circuit if you're still sore.",
            "Miss reps at the same weight two sessions in a row and the app drops it 10%.",
            "Training alone: set the safety pins just below the bottom of each squat and bench rep, and end every set with a rep left.",
        ),
    ),
    GuideSection(
        "Regular plan",
        listOf(
            "Main lifts: sets of 3 at your last easing-in weight. Add a rep to each set every week. At 5 × 5 (4 × 5 on deadlift), add 5 lb to bench and press or 10 lb to squat and deadlift, then go back to 3s.",
            "Other barbell and plate lifts: hit the top of the rep range on every set and the weight goes up.",
            "Kettlebells: the bells are fixed, so add reps, add a round, or cut rest. Move to the 50 when the 25 gets easy.",
            "Pull-ups and chin-ups: at the top of the range, add a plate on a dip belt. No belt? Take 3–4 seconds to lower.",
            "Conditioning: every 1–2 weeks, add an interval or bump the speed a notch.",
            "Every 5th week is a deload: half the sets, about 10% lighter. Turn one on early from the Lifts tab if joints ache or a lift stalls.",
            "Run down? Drop the Wednesday conditioning day first.",
        ),
    ),
)

@Composable
fun GuideScreen(state: GymState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { Text("Guide", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        items(sections) { section ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader(section.title)
                section.lines.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            val context = LocalContext.current
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("Check the timer alerts")
                Text(
                    "Tap the button, lock your phone, and put it in your pocket. In 10 seconds it should buzz " +
                        "and show \"Test timer: done\" on the lock screen. If it doesn't, make sure notifications " +
                        "are on for Home Gym and its battery setting isn't Restricted.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { Timers.start(context, TimerPlans.test()) }) {
                    Text("Try a 10-second timer")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("Working toward muscle-ups")
                Text(
                    "Test these once a month, right after the warm-up on Day 2.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Program.milestones.forEachIndexed { i, m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = i in state.milestones,
                            onCheckedChange = { on ->
                                Store.update { s -> s.copy(milestones = if (on) s.milestones + i else s.milestones - i) }
                            },
                        )
                        Text(m, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    "• At about 8 strict pull-ups: swap Day 2's push-ups for straight-bar dips, 3 × 5–8, and make the last 2 sets of Day 5's chin-ups chest-to-bar, pulling as fast as you can.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "• All three ticked: practice muscle-ups right after the warm-up on Days 2 and 5, 5 sets of 1–3. Until the first one comes, jump to the top and take 3–5 seconds to lower through the transition.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)) {
                UpdateSection(state)
            }
        }
    }
}
