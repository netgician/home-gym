package com.netgician.homegym

import java.time.LocalDate

// Plain Kotlin only in this file, Program.kt and Engine.kt, so the unit tests
// can run them on a computer without a phone.

enum class Place(val label: String) { BARN("Barn"), HOUSE("House") }

enum class Lift(val label: String, val upper: Boolean) {
    SQUAT("Back squat", upper = false),
    BENCH("Bench press", upper = true),
    DEADLIFT("Deadlift", upper = false),
    PRESS("Overhead press", upper = true),
}

/** How an exercise is logged. */
enum class Kind {
    /** Squat, bench, deadlift or press: weight comes from the lift's progression. */
    MAIN,

    /** Barbell or plate exercise with its own weight that goes up at the top of its rep range. */
    WEIGHTED,

    /** Reps only (pull-ups, push-ups). */
    BODYWEIGHT,

    /** Each set is just done or not (side plank). */
    TIMED,

    /** Rounds of a circuit or intervals, each done or not. */
    ROUNDS,

    /** A single step to tick off (warm-up, cool-down). */
    CHECK,
}

enum class Gear { BARBELL, PLATE, BODY }

enum class Phase { RAMP, REGULAR }

/** How the last ramp-in sets felt; sets the next jump. */
enum class Feel(val label: String) { EASY("Easy"), SOLID("Solid"), HARD("Hard") }

data class Exercise(
    val id: String,
    val tag: String,
    val name: String,
    val kind: Kind,
    val sets: Int = 1,
    val repLo: Int = 0,
    val repHi: Int = 0,
    /** Words after the reps, e.g. "per leg" or "s per side". */
    val unit: String = "",
    val restSec: Int = 0,
    val note: String = "",
    /** Shown in the first 2 weeks and in deload weeks. */
    val easyNote: String = "",
    val lift: Lift? = null,
    /** Sets while the lift is in the ramp-in. */
    val rampSets: Int = 5,
    val gear: Gear = Gear.BODY,
    val increment: Double = 5.0,
    val startWeight: Double = 0.0,
    /** Bodyweight sets with no fixed target ("stop 2 short of failure"). */
    val openEnded: Boolean = false,
    /** Lines listed under a round-based exercise. */
    val items: List<String> = emptyList(),
    /** Ask for the total time of the rounds. */
    val timed: Boolean = false,
    /** Done instead of this exercise while that lift is in the ramp-in. */
    val rampSwap: Exercise? = null,
    /** A timed hold done on each side (side plank). */
    val perSide: Boolean = false,
    /** Interval rounds: seconds of work, then seconds easy, with their names. */
    val workSec: Int = 0,
    val easySec: Int = 0,
    val workLabel: String = "",
    val easyLabel: String = "",
    /** A countdown for a warm-up or cool-down step. */
    val timerSec: Int = 0,
)

data class Day(
    val number: Int,
    val title: String,
    val focus: String,
    val place: Place,
    val minutes: String,
    val exercises: List<Exercise>,
)

data class LiftState(
    val phase: Phase,
    val weight: Double,
    /** Reps per set on the regular plan (3, 4 or 5). */
    val targetReps: Int = 3,
    /** Sessions in a row with missed reps. */
    val failStreak: Int = 0,
)

/** What has been tapped in so far for one exercise in today's workout. */
data class Entry(
    val weight: Double? = null,
    val reps: List<Int?> = emptyList(),
    val feel: Feel? = null,
    val timeSec: Int? = null,
) {
    val hasAny: Boolean get() = reps.any { it != null } || timeSec != null
}

data class LoggedEntry(
    val id: String,
    val name: String,
    val kind: Kind,
    val weight: Double?,
    val reps: List<Int?>,
    val timeSec: Int?,
)

data class Session(
    val date: LocalDate,
    val day: Int,
    val deload: Boolean,
    val entries: List<LoggedEntry>,
    val notes: List<String>,
)

data class GymState(
    val startDate: LocalDate,
    val lifts: Map<Lift, LiftState>,
    /** Current weight for each WEIGHTED exercise, by exercise id. */
    val weights: Map<String, Double> = emptyMap(),
    /** The day the last lift left the ramp-in; deload weeks count from here. */
    val regularSince: LocalDate? = null,
    /** Monday of a week the user asked to deload. */
    val deloadWeekOf: LocalDate? = null,
    /** Last finished day (1-6); 0 before the first workout. */
    val lastDay: Int = 0,
    /** Newest first. */
    val sessions: List<Session> = emptyList(),
    /** Unfinished workouts, by day number, then exercise id. */
    val drafts: Map<Int, Map<String, Entry>> = emptyMap(),
    /** Ticked muscle-up milestones, by index. */
    val milestones: Set<Int> = emptySet(),
    /**
     * The newest release GitHub showed at the last check. This is NOT "an update is
     * available": that is always worked out against the installed version
     * (see [UpdateRules.newer]), so it can't stay on screen after updating.
     */
    val latestRelease: UpdateInfo? = null,
    /** When the app last asked GitHub, in milliseconds since 1970. */
    val lastUpdateCheck: Long = 0,
    /** Seconds per hold for timed exercises, by exercise id. */
    val holds: Map<String, Int> = emptyMap(),
    /** The user said "Not now" to timer alerts. */
    val timerPromptDismissed: Boolean = false,
) {
    fun lift(l: Lift): LiftState = lifts[l] ?: Engine.startState(l)

    companion object {
        fun fresh(today: LocalDate) = GymState(
            startDate = today,
            lifts = Lift.entries.associateWith { Engine.startState(it) },
        )
    }
}

/** What to do for one exercise today, after phases, deloads and swaps. */
data class Prescription(
    val exercise: Exercise,
    val sets: Int,
    val repLo: Int,
    val repHi: Int,
    val weight: Double?,
    val phase: Phase?,
    val deload: Boolean,
    val swapped: Boolean,
    val easyNote: String?,
    /** Seconds per hold, for timed exercises. */
    val holdSec: Int? = null,
)
