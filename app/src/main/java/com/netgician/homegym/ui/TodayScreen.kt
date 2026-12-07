@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.netgician.homegym.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.netgician.homegym.Day
import com.netgician.homegym.Engine
import com.netgician.homegym.Entry
import com.netgician.homegym.Feel
import com.netgician.homegym.Gear
import com.netgician.homegym.GymState
import com.netgician.homegym.Kind
import com.netgician.homegym.Phase
import com.netgician.homegym.Prescription
import com.netgician.homegym.Program
import com.netgician.homegym.TimerPlans
import com.netgician.homegym.Timers
import com.netgician.homegym.Store
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d")

@Composable
fun TodayScreen(state: GymState) {
    val today = LocalDate.now()
    val next = Engine.nextDay(state)
    var selected by rememberSaveable { mutableIntStateOf(next) }
    LaunchedEffect(next) { selected = next }
    KeepScreenOn()

    val day = Program.day(selected)
    val draft = state.drafts[selected] ?: emptyMap()
    var summary by remember { mutableStateOf<List<String>?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { UpdateBanner(state) }
        item { TimerAlertsCard(state) }
        item { DayPicker(selected = selected, next = next, onPick = { selected = it }) }
        item { DayHeader(day = day, next = next, today = today) }
        item { PhaseBanner(state = state, today = today) }
        items(day.exercises, key = { it.id }) { ex ->
            val p = Engine.prescription(ex, state, today)
            val dayNumber = selected
            ExerciseCard(
                p = p,
                state = state,
                day = dayNumber,
                entry = draft[p.exercise.id] ?: Entry(),
                onChange = { e -> Store.update { Engine.withEntry(it, dayNumber, p.exercise.id, e) } },
            )
        }
        item {
            val hasLog = Engine.hasDraft(state, selected)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = {
                        val dayNumber = selected
                        var notes: List<String> = emptyList()
                        Store.update { s ->
                            val done = Engine.finish(s, dayNumber, LocalDate.now())
                            notes = done.notes
                            done.state
                        }
                        Timers.stop(context)
                        summary = notes
                    },
                    enabled = hasLog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text("Finish workout")
                }
                if (hasLog) {
                    TextButton(onClick = { confirmClear = true }) { Text("Clear what I've logged") }
                }
            }
        }
    }

    summary?.let { notes ->
        AlertDialog(
            onDismissRequest = { summary = null },
            title = { Text("Workout saved") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (notes.isEmpty()) Text("Nice work.") else notes.forEach { Text(it) }
                }
            },
            confirmButton = { TextButton(onClick = { summary = null }) { Text("Done") } },
        )
    }

    if (confirmClear) {
        val dayNumber = selected
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this workout?") },
            text = { Text("Everything you've tapped in for Day $dayNumber goes away. Weights don't change.") },
            confirmButton = {
                TextButton(onClick = {
                    Store.update { Engine.clearDraft(it, dayNumber) }
                    confirmClear = false
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun DayPicker(selected: Int, next: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Program.days.forEach { d ->
            FilterChip(
                selected = d.number == selected,
                onClick = { onPick(d.number) },
                label = {
                    Text(
                        text = "${d.number}",
                        fontWeight = if (d.number == next) FontWeight.Bold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}

@Composable
private fun DayHeader(day: Day, next: Int, today: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "Day ${day.number} · ${day.title}",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "${day.focus} · ${day.place.label} · ${day.minutes}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val upNext = if (day.number == next) "Up next." else "Up next is Day $next; this one works too."
        val sunday = if (today.dayOfWeek == DayOfWeek.SUNDAY) " Sunday is your rest day." else ""
        Text(
            text = upNext + sunday,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PhaseBanner(state: GymState, today: LocalDate) {
    val text = when {
        Engine.isDeload(state, today) ->
            "Deload week: half the sets, about 10% lighter. Weights don't go up this week."
        Engine.anyRamp(state) -> buildString {
            append("Easing back in, week ${Engine.rampWeek(state, today)}. Weight goes up every session.")
            if (Engine.inFirstTwoWeeks(state, today)) append(" First 2 weeks: fewer sets.")
        }
        else -> {
            val week = Engine.regularWeek(state, today) ?: 1
            val left = Engine.weeksToDeload(state, today) ?: 0
            "Regular plan, week $week. " + if (left == 1) "Deload next week." else "Deload in $left weeks."
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun ExerciseCard(p: Prescription, state: GymState, day: Int, entry: Entry, onChange: (Entry) -> Unit) {
    when (p.exercise.kind) {
        Kind.MAIN, Kind.WEIGHTED -> StrengthCard(p, state, entry, onChange)
        Kind.BODYWEIGHT, Kind.TIMED -> RepsCard(p, state, day, entry, onChange)
        Kind.ROUNDS -> RoundsCard(p, state, day, entry, onChange)
        Kind.CHECK -> CheckCard(p, day, entry, onChange)
    }
}

@Composable
private fun ExerciseFrame(p: Prescription, content: @Composable ColumnScope.() -> Unit) {
    val e = p.exercise
    val context = LocalContext.current
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (e.tag.isNotEmpty()) Tag(e.tag, Modifier.padding(end = 8.dp))
                Text(
                    text = e.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (e.restSec > 0) {
                    AssistChip(
                        onClick = { Timers.startRest(context, e.restSec) },
                        label = { Text("Rest ${Engine.mmss(e.restSec)}") },
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun Target(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Notes(p: Prescription) {
    p.easyNote?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
    if (p.exercise.note.isNotEmpty()) {
        Text(
            text = p.exercise.note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LastTime(state: GymState, id: String) {
    val last = Engine.last(state, id) ?: return
    Text(
        text = "Last time (${last.first.date.format(shortDate)}): ${Engine.describe(last.second)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SetRow(
    values: List<Int?>,
    labels: List<String>,
    onTap: (Int) -> Unit,
    onLong: ((Int) -> Unit)?,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        values.forEachIndexed { i, v ->
            SetCircle(
                filled = v != null,
                label = labels[i],
                onClick = { onTap(i) },
                onLongClick = onLong?.let { long -> { long(i) } },
            )
        }
    }
}

private fun List<Int?>.with(i: Int, v: Int?): List<Int?> = toMutableList().also { it[i] = v }

@Composable
private fun StrengthCard(p: Prescription, state: GymState, entry: Entry, onChange: (Entry) -> Unit) {
    val e = p.exercise
    val weight = entry.weight ?: p.weight ?: Engine.BAR
    val reps = Engine.padded(entry.reps, p.sets)
    var editing by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current

    ExerciseFrame(p) {
        Target(Engine.targetText(p.copy(weight = weight)))
        when (e.gear) {
            Gear.BARBELL -> {
                Stepper(
                    text = "${Engine.fmt(weight)} lb",
                    onMinus = { onChange(entry.copy(weight = maxOf(Engine.BAR, weight - 5), reps = reps)) },
                    onPlus = { onChange(entry.copy(weight = weight + 5, reps = reps)) },
                )
                Text(
                    text = Engine.plateText(weight),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Gear.PLATE -> Stepper(
                text = "${Engine.fmt(weight)} lb",
                onMinus = { onChange(entry.copy(weight = Engine.prevPlate(weight), reps = reps)) },
                onPlus = { onChange(entry.copy(weight = Engine.nextPlate(weight), reps = reps)) },
            )
            Gear.BODY -> Unit
        }
        SetRow(
            values = reps,
            labels = reps.map { it?.toString() ?: "" },
            onTap = { i ->
                val v = Engine.cycle(reps[i], p.repHi)
                if (reps[i] == null && v != null) Timers.startRestIfIdle(context, e.restSec)
                onChange(entry.copy(weight = weight, reps = reps.with(i, v)))
            },
            onLong = { i -> editing = i },
        )
        if (e.kind == Kind.MAIN && p.phase == Phase.RAMP && !p.deload && reps.all { it != null }) {
            FeelPicker(entry.feel ?: Feel.SOLID) { f -> onChange(entry.copy(weight = weight, reps = reps, feel = f)) }
        }
        Notes(p)
        LastTime(state, e.id)
    }

    editing?.let { i ->
        NumberDialog(
            title = "Set ${i + 1}",
            label = "Reps",
            initial = reps[i] ?: p.repHi,
            onDismiss = { editing = null },
            onSave = { v ->
                onChange(entry.copy(weight = weight, reps = reps.with(i, v)))
                editing = null
            },
        )
    }
}

@Composable
private fun FeelPicker(current: Feel, onPick: (Feel) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("How did it move?", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Feel.entries.forEach { f ->
                FilterChip(selected = f == current, onClick = { onPick(f) }, label = { Text(f.label) })
            }
        }
        Text(
            text = when (current) {
                Feel.EASY -> "Bar moved fast: big jump next time."
                Feel.SOLID -> "Bar is slowing a little: small jump next time."
                Feel.HARD -> "Sets of 5 feel hard: this lift moves to the regular plan."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RepsCard(p: Prescription, state: GymState, day: Int, entry: Entry, onChange: (Entry) -> Unit) {
    val e = p.exercise
    val timed = e.kind == Kind.TIMED
    val reps = Engine.padded(entry.reps, p.sets)
    var editing by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val running by Timers.running.collectAsState()

    ExerciseFrame(p) {
        Target(Engine.targetText(p))
        if (timed) {
            val hold = p.holdSec ?: e.repLo
            val mine = running?.spec?.exerciseId == e.id
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stepper(
                    text = "$hold s",
                    onMinus = { Store.update { Engine.setHold(it, e, hold - 5) } },
                    onPlus = { Store.update { Engine.setHold(it, e, hold + 5) } },
                )
                val open = Engine.firstOpen(entry.reps, p.sets)
                if (mine) {
                    OutlinedButton(onClick = { Timers.stop(context) }) { Text("Stop") }
                } else if (open != null) {
                    Button(onClick = { Timers.start(context, TimerPlans.hold(e, day, open, hold)) }) {
                        Text("Start set ${open + 1}")
                    }
                }
            }
        }
        SetRow(
            values = reps,
            labels = reps.map { if (it == null) "" else if (timed) "✓" else it.toString() },
            onTap = { i ->
                val v = if (timed) Engine.toggle(reps[i]) else Engine.cycle(reps[i], Engine.tapTarget(p, state, i))
                if (reps[i] == null && v != null) Timers.startRestIfIdle(context, e.restSec)
                onChange(entry.copy(reps = reps.with(i, v)))
            },
            onLong = { i: Int -> editing = i }.takeUnless { timed },
        )
        Notes(p)
        LastTime(state, e.id)
    }

    editing?.let { i ->
        NumberDialog(
            title = "Set ${i + 1}",
            label = "Reps",
            initial = reps[i] ?: Engine.tapTarget(p, state, i),
            onDismiss = { editing = null },
            onSave = { v ->
                onChange(entry.copy(reps = reps.with(i, v)))
                editing = null
            },
        )
    }
}

@Composable
private fun RoundsCard(p: Prescription, state: GymState, day: Int, entry: Entry, onChange: (Entry) -> Unit) {
    val e = p.exercise
    val rounds = Engine.padded(entry.reps, p.sets)
    val context = LocalContext.current
    val running by Timers.running.collectAsState()

    ExerciseFrame(p) {
        Target(Engine.targetText(p))
        e.items.forEach { line ->
            Text(text = "• $line", style = MaterialTheme.typography.bodyMedium)
        }
        if (e.workSec > 0) {
            val open = Engine.firstOpen(entry.reps, p.sets)
            if (running?.spec?.exerciseId == e.id) {
                OutlinedButton(onClick = { Timers.stop(context) }) { Text("Stop intervals") }
            } else if (open != null) {
                Button(onClick = {
                    Timers.start(context, TimerPlans.intervals(e, day, p.sets, open, easyWeek = p.easyNote != null))
                }) {
                    Text(if (open == 0) "Start intervals" else "Start from round ${open + 1}")
                }
            }
        }
        SetRow(
            values = rounds,
            labels = rounds.mapIndexed { i, v -> if (v != null) "✓" else "${i + 1}" },
            onTap = { i ->
                val v = Engine.toggle(rounds[i])
                if (rounds[i] == null && v != null && i < p.sets - 1) Timers.startRestIfIdle(context, e.restSec)
                onChange(entry.copy(reps = rounds.with(i, v)))
            },
            onLong = null,
        )
        if (e.timed) {
            StopwatchRow(day, e.id)
            TimeField(e.id, entry, onChange)
        }
        Notes(p)
        LastTime(state, e.id)
    }
}

@Composable
private fun StopwatchRow(day: Int, id: String) {
    val sw by Timers.stopwatch.collectAsState()
    val mine = sw?.let { it.day == day && it.exerciseId == id } == true
    var now by remember { mutableLongStateOf(Timers.now()) }
    LaunchedEffect(mine) {
        while (mine) {
            now = Timers.now()
            delay(250)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val running = sw
        if (mine && running != null) {
            Text(
                text = Engine.mmss(((now - running.startedAt) / 1000).toInt().coerceAtLeast(0)),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Button(onClick = { Timers.stopStopwatch() }) { Text("Stop") }
        } else {
            OutlinedButton(onClick = { Timers.startStopwatch(day, id) }) { Text("Start stopwatch") }
        }
    }
}

@Composable
private fun TimeField(id: String, entry: Entry, onChange: (Entry) -> Unit) {
    var text by remember(id) { mutableStateOf(entry.timeSec?.let { Engine.mmss(it) } ?: "") }
    // The stopwatch fills the time in; show it unless it's what's already typed.
    LaunchedEffect(entry.timeSec) {
        if (Engine.parseTime(text) != entry.timeSec) text = entry.timeSec?.let { Engine.mmss(it) } ?: ""
    }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            val clean = v.map { c -> if (c == '.' || c == ',' || c == ' ') ':' else c }
                .filter { it.isDigit() || it == ':' }
                .joinToString("")
                .take(6)
            text = clean
            onChange(entry.copy(timeSec = Engine.parseTime(clean)))
        },
        label = { Text("Total time, min:sec") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun CheckCard(p: Prescription, day: Int, entry: Entry, onChange: (Entry) -> Unit) {
    val e = p.exercise
    val done = entry.reps.firstOrNull() != null
    val flip = { onChange(entry.copy(reps = listOf(if (done) null else 1))) }
    val context = LocalContext.current
    val running by Timers.running.collectAsState()
    ElevatedCard(onClick = flip, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = done, onCheckedChange = { flip() })
            Text(text = e.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (e.timerSec > 0 && !done) {
                if (running?.spec?.exerciseId == e.id) {
                    TextButton(onClick = { Timers.stop(context) }) { Text("Stop") }
                } else {
                    TextButton(onClick = { Timers.start(context, TimerPlans.step(e, day)) }) {
                        Text("Start ${Engine.mmss(e.timerSec)}")
                    }
                }
            }
        }
    }
}
