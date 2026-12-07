package com.netgician.homegym

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/** The plan's rules: what to lift today and what to lift next time. */
object Engine {
    const val BAR = 45.0

    /** Plates for loading the bar, biggest first. */
    val BAR_PLATES = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)

    /** Plates you can hold for plate exercises, smallest first. */
    val HOLD_PLATES = listOf(5.0, 10.0, 25.0, 35.0, 45.0)

    fun startState(lift: Lift) = LiftState(Phase.RAMP, floorFor(lift))

    /** Deadlift starts at 135 so 45 lb plates put the bar at the right height. */
    fun floorFor(lift: Lift): Double = if (lift == Lift.DEADLIFT) 135.0 else BAR

    private fun bigJump(lift: Lift) = if (lift.upper) 10.0 else 20.0
    private fun smallJump(lift: Lift) = if (lift.upper) 5.0 else 10.0

    // ---- Calendar -------------------------------------------------------------------------------

    fun nextDay(s: GymState): Int = s.lastDay % Program.days.size + 1

    fun monday(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())

    fun inFirstTwoWeeks(s: GymState, today: LocalDate): Boolean = today.isBefore(s.startDate.plusDays(14))

    fun anyRamp(s: GymState): Boolean = Lift.entries.any { s.lift(it).phase == Phase.RAMP }

    /** Week of the ramp-in, counting the start week as 1. */
    fun rampWeek(s: GymState, today: LocalDate): Int =
        ChronoUnit.WEEKS.between(monday(s.startDate), monday(today)).toInt() + 1

    /** Week of the regular plan, counting the week the ramp-in ended as 1. */
    fun regularWeek(s: GymState, today: LocalDate): Int? =
        s.regularSince?.let { ChronoUnit.WEEKS.between(monday(it), monday(today)).toInt() + 1 }

    fun isDeload(s: GymState, today: LocalDate): Boolean {
        if (s.deloadWeekOf != null && s.deloadWeekOf == monday(today)) return true
        if (anyRamp(s)) return false
        val week = regularWeek(s, today) ?: return false
        return week % 5 == 0
    }

    /** Weeks until the next planned deload, or null during the ramp-in. */
    fun weeksToDeload(s: GymState, today: LocalDate): Int? {
        if (anyRamp(s)) return null
        val week = regularWeek(s, today) ?: return null
        return (5 - week % 5) % 5
    }

    // ---- Today's targets ------------------------------------------------------------------------

    /** The exercise actually done: a ramp-in swap, or the exercise itself. */
    fun effective(ex: Exercise, s: GymState): Pair<Exercise, Boolean> {
        val swap = ex.rampSwap
        val lift = swap?.lift
        if (swap != null && lift != null && s.lift(lift).phase == Phase.RAMP) return swap to true
        return ex to false
    }

    fun prescription(ex: Exercise, s: GymState, today: LocalDate): Prescription {
        val (e, swapped) = effective(ex, s)
        val deload = isDeload(s, today)
        val early = inFirstTwoWeeks(s, today)
        val easy = e.easyNote.takeIf { it.isNotEmpty() && (early || deload) }
        return when (e.kind) {
            Kind.MAIN -> {
                val lift = requireNotNull(e.lift)
                val ls = s.lift(lift)
                val ramp = ls.phase == Phase.RAMP
                var sets = if (ramp) e.rampSets else e.sets
                val reps = if (ramp) 5 else ls.targetReps
                var weight = ls.weight
                if (early) sets = minOf(sets, 3)
                if (deload) {
                    sets = half(sets)
                    weight = lighter(weight, floorFor(lift))
                }
                Prescription(e, sets, reps, reps, weight, ls.phase, deload, swapped, easy)
            }
            Kind.WEIGHTED -> {
                var sets = e.sets
                var weight = s.weights[e.id] ?: e.startWeight
                if (early) sets = minOf(sets, 2)
                if (deload) {
                    sets = half(sets)
                    if (e.gear == Gear.BARBELL) weight = lighter(weight, BAR)
                }
                Prescription(e, sets, e.repLo, e.repHi, weight, null, deload, swapped, easy)
            }
            Kind.BODYWEIGHT, Kind.TIMED -> {
                var sets = e.sets
                if (early) sets = minOf(sets, 2)
                if (deload) sets = half(sets)
                val hold = if (e.kind == Kind.TIMED) holdFor(e, s) else null
                Prescription(e, sets, e.repLo, e.repHi, null, null, deload, swapped, easy, hold)
            }
            Kind.ROUNDS, Kind.CHECK -> Prescription(e, e.sets, 0, 0, null, null, deload, swapped, easy)
        }
    }

    // ---- Logging --------------------------------------------------------------------------------

    /** One tap on a set: empty → target → one less … → 0 → empty. */
    fun cycle(value: Int?, target: Int): Int? = when {
        value == null -> target
        value > 0 -> value - 1
        else -> null
    }

    /** One tap on a done-or-not set or round. */
    fun toggle(value: Int?): Int? = if (value == null) 1 else null

    fun padded(reps: List<Int?>, size: Int): List<Int?> =
        List(size) { i -> reps.getOrNull(i) }

    fun withEntry(s: GymState, day: Int, id: String, entry: Entry): GymState {
        val draft = s.drafts[day] ?: emptyMap()
        return s.copy(drafts = s.drafts + (day to (draft + (id to entry))))
    }

    fun clearDraft(s: GymState, day: Int): GymState = s.copy(drafts = s.drafts - day)

    fun hasDraft(s: GymState, day: Int): Boolean = s.drafts[day]?.values?.any { it.hasAny } == true

    // ---- Finishing a workout --------------------------------------------------------------------

    data class Finished(val state: GymState, val notes: List<String>)

    fun finish(s: GymState, dayNumber: Int, today: LocalDate): Finished {
        val day = Program.day(dayNumber)
        val draft = s.drafts[dayNumber] ?: emptyMap()
        val deload = isDeload(s, today)
        val lifts = s.lifts.toMutableMap()
        val weights = s.weights.toMutableMap()
        val holds = s.holds.toMutableMap()
        val notes = mutableListOf<String>()
        val logged = mutableListOf<LoggedEntry>()

        for (ex in day.exercises) {
            val p = prescription(ex, s, today)
            val e = p.exercise
            val entry = draft[e.id] ?: continue
            if (!entry.hasAny) continue
            val reps = padded(entry.reps, p.sets)
            val used = entry.weight ?: p.weight
            logged += LoggedEntry(e.id, e.name, e.kind, used, reps, entry.timeSec)
            if (deload) continue

            when (e.kind) {
                Kind.MAIN -> {
                    if (used == null) continue
                    val lift = requireNotNull(e.lift)
                    val current = lifts[lift] ?: startState(lift)
                    val (next, note) = progressLift(current, lift, used, reps, p.repHi, entry.feel ?: Feel.SOLID)
                    lifts[lift] = next
                    notes += note
                }
                Kind.WEIGHTED -> {
                    if (used == null) continue
                    val (next, note) = progressWeighted(e, used, reps, p.repHi)
                    weights[e.id] = next
                    if (note != null) notes += note
                }
                Kind.TIMED -> {
                    val hold = p.holdSec ?: e.repLo
                    val next = progressHold(e, hold, reps)
                    if (next != hold) {
                        holds[e.id] = next
                        notes += "${e.name}: ${next} s holds next time."
                    }
                }
                else -> Unit
            }
        }

        if (deload && logged.isNotEmpty()) notes += "Deload week: weights stay where they are."

        var regularSince = s.regularSince
        if (regularSince == null && Lift.entries.all { (lifts[it] ?: startState(it)).phase == Phase.REGULAR }) {
            regularSince = today
            notes += "All four lifts are on the regular plan now. A deload week comes every 5th week."
        }

        val session = Session(today, dayNumber, deload, logged, notes)
        val next = s.copy(
            lifts = lifts,
            weights = weights,
            holds = holds,
            regularSince = regularSince,
            lastDay = dayNumber,
            sessions = listOf(session) + s.sessions,
            drafts = s.drafts - dayNumber,
        )
        return Finished(next, notes)
    }

    fun progressLift(
        ls: LiftState,
        lift: Lift,
        used: Double,
        reps: List<Int?>,
        target: Int,
        feel: Feel,
    ): Pair<LiftState, String> {
        val made = reps.isNotEmpty() && reps.all { it != null && it >= target }
        val name = lift.label
        if (!made) {
            val streak = ls.failStreak + 1
            if (streak >= 2) {
                val dropped = lighter(used, floorFor(lift))
                val reset = if (ls.phase == Phase.REGULAR) 3 else ls.targetReps
                return LiftState(ls.phase, dropped, reset, 0) to
                    "$name: missed reps two sessions in a row. Dropping 10% to ${fmt(dropped)} lb."
            }
            return LiftState(ls.phase, used, ls.targetReps, streak) to
                "$name: missed some reps. Same weight next time."
        }
        if (ls.phase == Phase.RAMP) {
            return when (feel) {
                Feel.HARD -> LiftState(Phase.REGULAR, used, 3, 0) to
                    "$name: moving to the regular plan. Next time 5 sets of 3 at ${fmt(used)} lb."
                Feel.EASY -> {
                    val n = used + bigJump(lift)
                    LiftState(Phase.RAMP, n, ls.targetReps, 0) to "$name: ${fmt(n)} lb next time (+${fmt(bigJump(lift))})."
                }
                Feel.SOLID -> {
                    val n = used + smallJump(lift)
                    LiftState(Phase.RAMP, n, ls.targetReps, 0) to "$name: ${fmt(n)} lb next time (+${fmt(smallJump(lift))})."
                }
            }
        }
        if (target < 5) {
            return LiftState(Phase.REGULAR, used, target + 1, 0) to
                "$name: same weight next time, aim for ${target + 1} reps a set."
        }
        val n = used + smallJump(lift)
        return LiftState(Phase.REGULAR, n, 3, 0) to "$name: ${fmt(n)} lb next time, back to sets of 3."
    }

    fun progressWeighted(e: Exercise, used: Double, reps: List<Int?>, top: Int): Pair<Double, String?> {
        val made = reps.isNotEmpty() && reps.all { it != null && it >= top }
        if (!made) return used to null
        val next = when (e.gear) {
            Gear.PLATE -> nextPlate(used)
            else -> used + e.increment
        }
        if (next == used) return used to null
        return next to "${e.name}: ${fmt(next)} lb next time."
    }

    /** Every set held for the full time: 5 s longer next time, up to the top of the range. */
    fun progressHold(e: Exercise, hold: Int, reps: List<Int?>): Int {
        val made = reps.isNotEmpty() && reps.all { it != null }
        return if (made && hold < e.repHi) minOf(e.repHi, hold + 5) else hold
    }

    fun holdFor(e: Exercise, s: GymState): Int = s.holds[e.id] ?: e.repLo

    fun setHold(s: GymState, e: Exercise, seconds: Int): GymState =
        s.copy(holds = s.holds + (e.id to seconds.coerceIn(10, 120)))

    /** Ticks off one set or round, the way a finished timer does. */
    fun markDone(s: GymState, day: Int, id: String, index: Int): GymState {
        val entry = s.drafts[day]?.get(id) ?: Entry()
        val reps = padded(entry.reps, maxOf(entry.reps.size, index + 1)).toMutableList()
        if (reps[index] == null) reps[index] = 1
        return withEntry(s, day, id, entry.copy(reps = reps))
    }

    /** The first set or round not done yet, or null when they all are. */
    fun firstOpen(reps: List<Int?>, size: Int): Int? = padded(reps, size).indexOfFirst { it == null }.takeIf { it >= 0 }

    // ---- Manual changes -------------------------------------------------------------------------

    fun setLift(s: GymState, lift: Lift, ls: LiftState, today: LocalDate): GymState {
        val lifts = s.lifts + (lift to ls)
        val allRegular = Lift.entries.all { (lifts[it] ?: startState(it)).phase == Phase.REGULAR }
        val since = when {
            !allRegular -> null
            s.regularSince != null -> s.regularSince
            else -> today
        }
        return s.copy(lifts = lifts, regularSince = since)
    }

    fun toggleDeload(s: GymState, today: LocalDate): GymState {
        val week = monday(today)
        return s.copy(deloadWeekOf = if (s.deloadWeekOf == week) null else week)
    }

    // ---- Weights and plates ---------------------------------------------------------------------

    fun round5(x: Double): Double = (x / 5.0).roundToLong() * 5.0

    fun lighter(weight: Double, floor: Double): Double = maxOf(floor, round5(weight * 0.9))

    fun half(sets: Int): Int = (sets + 1) / 2

    fun nextPlate(w: Double): Double = HOLD_PLATES.firstOrNull { it > w } ?: w

    fun prevPlate(w: Double): Double = HOLD_PLATES.lastOrNull { it < w } ?: w

    /** "Per side: 45 + 10" for a barbell weight. */
    fun plateText(weight: Double): String {
        if (weight <= BAR) return "Empty bar"
        var left = (weight - BAR) / 2
        val used = mutableListOf<Double>()
        for (p in BAR_PLATES) {
            while (left >= p - 1e-6) {
                used += p
                left -= p
            }
        }
        val base = "Per side: " + used.joinToString(" + ") { fmt(it) }
        return if (left > 0.01) "$base (${fmt(left)} lb short)" else base
    }

    fun fmt(w: Double): String = if (w == Math.floor(w)) w.toLong().toString() else w.toString()

    fun mmss(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

    /** "18:30" or "18" (minutes) to seconds. */
    fun parseTime(text: String): Int? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val parts = t.split(":")
        return when (parts.size) {
            1 -> parts[0].toIntOrNull()?.times(60)
            2 -> {
                val m = parts[0].ifEmpty { "0" }.toIntOrNull() ?: return null
                val sec = parts[1].toIntOrNull() ?: return null
                if (sec > 59) null else m * 60 + sec
            }
            else -> null
        }
    }

    // ---- Words for the screens ------------------------------------------------------------------

    fun targetText(p: Prescription): String {
        val e = p.exercise
        val reps = if (p.repLo == p.repHi) "${p.repHi}" else "${p.repLo}–${p.repHi}"
        val unit = if (e.unit.isNotEmpty()) " ${e.unit}" else ""
        val w = p.weight
        return when (e.kind) {
            Kind.MAIN -> "${p.sets} × $reps at ${fmt(w ?: BAR)} lb"
            Kind.WEIGHTED -> when (e.gear) {
                Gear.PLATE -> {
                    val plate = if (e.id == "lateral") "${fmt(w ?: 0.0)} lb plates" else "a ${fmt(w ?: 0.0)} lb plate"
                    "${p.sets} × $reps$unit with $plate"
                }
                else -> "${p.sets} × $reps$unit at ${fmt(w ?: BAR)} lb"
            }
            Kind.BODYWEIGHT -> if (e.openEnded) "${p.sets} sets, 2 reps short of failure" else "${p.sets} × $reps$unit"
            Kind.TIMED -> {
                val hold = p.holdSec ?: p.repLo
                val side = if (e.perSide) " per side" else ""
                val build = if (hold < e.repHi) ", building to ${e.repHi} s" else ""
                "${p.sets} × $hold s$side$build"
            }
            Kind.ROUNDS -> "${p.sets} rounds"
            Kind.CHECK -> ""
        }
    }

    fun describe(le: LoggedEntry): String {
        val done = le.reps.count { it != null }
        val reps = le.reps.joinToString(", ") { it?.toString() ?: "–" }
        return when (le.kind) {
            Kind.MAIN, Kind.WEIGHTED -> "${fmt(le.weight ?: 0.0)} lb × $reps"
            Kind.BODYWEIGHT -> reps
            Kind.TIMED -> "$done of ${le.reps.size} sets"
            Kind.ROUNDS -> "$done of ${le.reps.size} rounds" + (le.timeSec?.let { " in ${mmss(it)}" } ?: "")
            Kind.CHECK -> "Done"
        }
    }

    /** The most recent time this exercise was logged. */
    fun last(s: GymState, id: String): Pair<Session, LoggedEntry>? {
        for (session in s.sessions) {
            val e = session.entries.firstOrNull { it.id == id }
            if (e != null) return session to e
        }
        return null
    }

    /** What the first tap fills in for an open-ended set: last time's reps, or the default. */
    fun tapTarget(p: Prescription, s: GymState, setIndex: Int): Int {
        if (!p.exercise.openEnded) return p.repHi
        val prev = last(s, p.exercise.id)?.second?.reps?.getOrNull(setIndex)
        return prev ?: p.repHi
    }
}
