package com.netgician.homegym.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netgician.homegym.Engine
import com.netgician.homegym.Exercise
import com.netgician.homegym.Gear
import com.netgician.homegym.GymState
import com.netgician.homegym.Lift
import com.netgician.homegym.LiftState
import com.netgician.homegym.Phase
import com.netgician.homegym.Program
import com.netgician.homegym.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val longDate = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
fun LiftsScreen(state: GymState) {
    val today = LocalDate.now()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Lifts", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "What the app gives you next time. Change anything that's off.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { SectionHeader("Main lifts") }
        items(Lift.entries) { lift -> LiftCard(lift, state.lift(lift), today) }
        item { SectionHeader("This week") }
        item { DeloadCard(state, today) }
        item { SectionHeader("Other weights") }
        items(Program.weighted, key = { it.id }) { ex -> WeightCard(ex, state) }
        item {
            Text(
                text = "Started ${state.startDate.format(longDate)}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            )
        }
    }
}

private fun change(lift: Lift, today: LocalDate, transform: (LiftState) -> LiftState) {
    Store.update { s -> Engine.setLift(s, lift, transform(s.lift(lift)), today) }
}

@Composable
private fun LiftCard(lift: Lift, ls: LiftState, today: LocalDate) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = lift.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Tag(if (ls.phase == Phase.RAMP) "Easing in" else "Regular")
            }
            val reps = if (ls.phase == Phase.RAMP) 5 else ls.targetReps
            Text("Next: sets of $reps at ${Engine.fmt(ls.weight)} lb", style = MaterialTheme.typography.bodyLarge)
            Text(Engine.plateText(ls.weight), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            Stepper(
                text = "${Engine.fmt(ls.weight)} lb",
                onMinus = { change(lift, today) { it.copy(weight = maxOf(Engine.floorFor(lift), it.weight - 5)) } },
                onPlus = { change(lift, today) { it.copy(weight = it.weight + 5) } },
            )
            if (ls.phase == Phase.RAMP) {
                OutlinedButton(onClick = {
                    change(lift, today) { it.copy(phase = Phase.REGULAR, targetReps = 3, failStreak = 0) }
                }) { Text("Move to the regular plan") }
            } else {
                TextButton(onClick = {
                    change(lift, today) { it.copy(phase = Phase.RAMP, failStreak = 0) }
                }) { Text("Back to easing in") }
            }
        }
    }
}

@Composable
private fun DeloadCard(state: GymState, today: LocalDate) {
    val on = Engine.isDeload(state, today)
    val manual = state.deloadWeekOf == Engine.monday(today)
    val planned = on && !manual
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Deload this week", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (planned) {
                        "This is a planned deload week."
                    } else {
                        "Half the sets, about 10% lighter. Turn it on if joints ache or a lift stalls."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = on,
                onCheckedChange = { Store.update { Engine.toggleDeload(it, today) } },
                enabled = !planned,
            )
        }
    }
}

@Composable
private fun WeightCard(ex: Exercise, state: GymState) {
    val w = state.weights[ex.id] ?: ex.startWeight
    val dayNumber = Program.days.firstOrNull { d -> d.exercises.any { it.id == ex.id } }?.number
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ex.name, style = MaterialTheme.typography.titleSmall)
                if (dayNumber != null) {
                    Text(
                        "Day $dayNumber",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Stepper(
                text = "${Engine.fmt(w)} lb",
                onMinus = { setWeight(ex) { cur -> if (ex.gear == Gear.PLATE) Engine.prevPlate(cur) else maxOf(Engine.BAR, cur - 5) } },
                onPlus = { setWeight(ex) { cur -> if (ex.gear == Gear.PLATE) Engine.nextPlate(cur) else cur + 5 } },
            )
        }
    }
}

private fun setWeight(ex: Exercise, transform: (Double) -> Double) {
    Store.update { s ->
        val cur = s.weights[ex.id] ?: ex.startWeight
        s.copy(weights = s.weights + (ex.id to transform(cur)))
    }
}
