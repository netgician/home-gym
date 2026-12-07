package com.netgician.homegym

// Plain Kotlin: what each timer does, step by step. Timers.kt runs it on the phone.

enum class TimerKind { REST, HOLD, INTERVALS, STEP }

/** One stretch of a timer. [marks] = the set or round to tick off when it ends. */
data class TimerStep(val label: String, val seconds: Int, val marks: Int? = null)

data class TimerSpec(
    val kind: TimerKind,
    val title: String,
    val phases: List<TimerStep>,
    val day: Int? = null,
    val exerciseId: String? = null,
    /** Rest to start when the last phase ends. */
    val restAfterSec: Int = 0,
)

/** A timer that's going. Times are phone uptime in milliseconds (SystemClock.elapsedRealtime). */
data class RunningTimer(val spec: TimerSpec, val phaseIndex: Int, val phaseEndsAt: Long) {
    val phase: TimerStep get() = spec.phases[phaseIndex]
    fun remainingMs(now: Long): Long = (phaseEndsAt - now).coerceAtLeast(0)
}

/** A set or round to tick off in a day's workout. */
data class Mark(val day: Int, val exerciseId: String, val index: Int)

/** A phase that just ended, and what comes next (null when the timer is done). */
data class Ended(val title: String, val phase: TimerStep, val next: TimerStep?)

data class Advance(val running: RunningTimer?, val ended: List<Ended>, val marks: List<Mark>)

object TimerPlans {
    const val GET_READY = 5
    const val SWITCH_SIDES = 5

    fun rest(seconds: Int) = TimerSpec(TimerKind.REST, "Rest", listOf(TimerStep("Rest", seconds)))

    /** A timed hold for one set: both sides when the exercise is per side. Rest follows. */
    fun hold(e: Exercise, day: Int, setIndex: Int, holdSec: Int): TimerSpec {
        val phases = mutableListOf(TimerStep("Get ready", GET_READY))
        if (e.perSide) {
            phases += TimerStep("First side", holdSec)
            phases += TimerStep("Switch sides", SWITCH_SIDES)
            phases += TimerStep("Second side", holdSec, marks = setIndex)
        } else {
            phases += TimerStep("Hold", holdSec, marks = setIndex)
        }
        return TimerSpec(TimerKind.HOLD, "${e.name}, set ${setIndex + 1}", phases, day, e.id, e.restSec)
    }

    /** Work and easy stretches for each round still to do, starting at [firstRound] (0-based). */
    fun intervals(e: Exercise, day: Int, rounds: Int, firstRound: Int, easyWeek: Boolean): TimerSpec {
        val work = if (easyWeek) "Easy jog" else e.workLabel
        val phases = mutableListOf(TimerStep("Get ready", GET_READY))
        for (r in firstRound until rounds) {
            phases += TimerStep("Round ${r + 1} of $rounds: $work", e.workSec)
            phases += TimerStep("Round ${r + 1} of $rounds: ${e.easyLabel}", e.easySec, marks = r)
        }
        return TimerSpec(TimerKind.INTERVALS, e.name, phases, day, e.id)
    }

    /** A warm-up or cool-down countdown that ticks the step off when it ends. */
    fun step(e: Exercise, day: Int): TimerSpec =
        TimerSpec(TimerKind.STEP, e.name.substringBefore(","), listOf(TimerStep("Time left", e.timerSec, marks = 0)), day, e.id)

    /** A short timer for checking that alerts come through with the phone locked. */
    fun test(): TimerSpec = TimerSpec(TimerKind.STEP, "Test timer", listOf(TimerStep("Lock your phone now", 10)))

    fun start(spec: TimerSpec, now: Long) = RunningTimer(spec, 0, now + spec.phases[0].seconds * 1000L)

    /**
     * Moves the timer past every phase that has ended by [now]. Safe to call as often as
     * you like (the screen calls it several times a second, the alarm once a phase): it
     * only does something when a phase is actually over.
     */
    fun advance(rt: RunningTimer?, now: Long): Advance {
        var cur = rt ?: return Advance(null, emptyList(), emptyList())
        val ended = mutableListOf<Ended>()
        val marks = mutableListOf<Mark>()
        while (now >= cur.phaseEndsAt) {
            val spec = cur.spec
            val p = cur.phase
            val day = spec.day
            val id = spec.exerciseId
            if (p.marks != null && day != null && id != null) marks += Mark(day, id, p.marks)
            val nextIndex = cur.phaseIndex + 1
            if (nextIndex < spec.phases.size) {
                val np = spec.phases[nextIndex]
                ended += Ended(spec.title, p, np)
                cur = RunningTimer(spec, nextIndex, cur.phaseEndsAt + np.seconds * 1000L)
            } else if (spec.kind != TimerKind.REST && spec.restAfterSec > 0) {
                val rest = rest(spec.restAfterSec)
                ended += Ended(spec.title, p, rest.phases[0])
                cur = RunningTimer(rest, 0, cur.phaseEndsAt + spec.restAfterSec * 1000L)
            } else {
                ended += Ended(spec.title, p, null)
                return Advance(null, ended, marks)
            }
        }
        return Advance(cur, ended, marks)
    }

    /** Ends the current phase right away (the Next button). */
    fun skip(rt: RunningTimer, now: Long): Advance =
        advance(rt.copy(phaseEndsAt = minOf(rt.phaseEndsAt, now)), now)

    /** What the alert says when a phase ends. */
    fun alertText(e: Ended): Pair<String, String> {
        val next = e.next
        return when {
            next == null && e.phase.label == "Rest" -> "Rest's up" to "Time for your next set."
            next == null -> "${e.title}: done" to "Nice work."
            next.label == "Rest" -> "Set done: rest" to "Rest ${Engine.mmss(next.seconds)}."
            else -> next.label to "${Engine.mmss(next.seconds)}"
        }
    }
}
