package com.netgician.homegym

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EngineTest {
    // A Monday, so week maths is easy to follow.
    private val start = LocalDate.of(2026, 12, 7)

    private fun fresh() = GymState.fresh(start)

    private fun ex(id: String): Exercise =
        Program.days.flatMap { it.exercises }.first { it.id == id }

    private fun log(s: GymState, day: Int, id: String, reps: List<Int?>, weight: Double? = null, feel: Feel? = null) =
        Engine.withEntry(s, day, id, Entry(weight = weight, reps = reps, feel = feel))

    private fun allRegular(s: GymState, since: LocalDate): GymState = s.copy(
        lifts = s.lifts.mapValues { (_, v) -> v.copy(phase = Phase.REGULAR, targetReps = 3) },
        regularSince = since,
    )

    @Test
    fun freshStateStartsOnDayOneWithRampInWeights() {
        val s = fresh()
        assertEquals(1, Engine.nextDay(s))
        assertEquals(Phase.RAMP, s.lift(Lift.SQUAT).phase)
        assertEquals(45.0, s.lift(Lift.SQUAT).weight, 0.001)
        assertEquals(135.0, s.lift(Lift.DEADLIFT).weight, 0.001)
    }

    @Test
    fun daysRotateAndWrapAfterSix() {
        assertEquals(4, Engine.nextDay(fresh().copy(lastDay = 3)))
        assertEquals(1, Engine.nextDay(fresh().copy(lastDay = 6)))
    }

    @Test
    fun firstTwoWeeksUseFewerSets() {
        val s = fresh()
        val early = Engine.prescription(ex("squat"), s, start)
        assertEquals(3, early.sets)
        assertEquals(5, early.repHi)
        assertEquals(2, Engine.prescription(ex("rdl"), s, start).sets)
        val later = Engine.prescription(ex("squat"), s, start.plusDays(14))
        assertEquals(5, later.sets)
        assertEquals(3, Engine.prescription(ex("deadlift"), s, start.plusDays(14)).sets)
        assertEquals(3, Engine.prescription(ex("rdl"), s, start.plusDays(14)).sets)
    }

    @Test
    fun rampInSwapsFrontSquatAndInclineUntilThoseLiftsGoRegular() {
        val s = fresh()
        val d4 = Engine.prescription(ex("front-squat"), s, start)
        assertEquals("squat-2", d4.exercise.id)
        assertTrue(d4.swapped)
        val regularSquat = Engine.setLift(s, Lift.SQUAT, LiftState(Phase.REGULAR, 185.0), start)
        assertEquals("front-squat", Engine.prescription(ex("front-squat"), regularSquat, start).exercise.id)
        assertEquals("bench-2", Engine.prescription(ex("incline"), regularSquat, start).exercise.id)
    }

    @Test
    fun rampInJumpsFollowHowItFelt() {
        val later = start.plusDays(14)
        fun squatAfter(feel: Feel): LiftState {
            val s = log(fresh(), 1, "squat", List(5) { 5 }, weight = 95.0, feel = feel)
            return Engine.finish(s, 1, later).state.lift(Lift.SQUAT)
        }
        assertEquals(105.0, squatAfter(Feel.SOLID).weight, 0.001)
        assertEquals(115.0, squatAfter(Feel.EASY).weight, 0.001)
        val hard = squatAfter(Feel.HARD)
        assertEquals(Phase.REGULAR, hard.phase)
        assertEquals(95.0, hard.weight, 0.001)
        assertEquals(3, hard.targetReps)

        val bench = log(fresh(), 2, "bench", List(5) { 5 }, weight = 95.0, feel = Feel.SOLID)
        assertEquals(100.0, Engine.finish(bench, 2, later).state.lift(Lift.BENCH).weight, 0.001)
    }

    @Test
    fun missingRepsTwiceDropsTenPercent() {
        val later = start.plusDays(14)
        var s = log(fresh(), 1, "squat", listOf(5, 5, 4, 3, 3), weight = 200.0)
        s = Engine.finish(s, 1, later).state
        assertEquals(200.0, s.lift(Lift.SQUAT).weight, 0.001)
        assertEquals(1, s.lift(Lift.SQUAT).failStreak)
        s = log(s, 1, "squat", listOf(5, 5, 5, 4, 3), weight = 200.0)
        s = Engine.finish(s, 1, later).state
        assertEquals(180.0, s.lift(Lift.SQUAT).weight, 0.001)
        assertEquals(0, s.lift(Lift.SQUAT).failStreak)
    }

    @Test
    fun deadliftNeverDropsBelow135() {
        val ls = LiftState(Phase.RAMP, 135.0, failStreak = 1)
        val (next, _) = Engine.progressLift(ls, Lift.DEADLIFT, 135.0, listOf(5, 2, 0), 5, Feel.SOLID)
        assertEquals(135.0, next.weight, 0.001)
    }

    @Test
    fun regularPlanAddsRepsThenWeight() {
        var ls = LiftState(Phase.REGULAR, 225.0, targetReps = 3)
        ls = Engine.progressLift(ls, Lift.SQUAT, 225.0, List(5) { 3 }, 3, Feel.SOLID).first
        assertEquals(4, ls.targetReps)
        ls = Engine.progressLift(ls, Lift.SQUAT, 225.0, List(5) { 4 }, 4, Feel.SOLID).first
        assertEquals(5, ls.targetReps)
        ls = Engine.progressLift(ls, Lift.SQUAT, 225.0, List(5) { 5 }, 5, Feel.SOLID).first
        assertEquals(235.0, ls.weight, 0.001)
        assertEquals(3, ls.targetReps)
        val press = Engine.progressLift(LiftState(Phase.REGULAR, 115.0, 5), Lift.PRESS, 115.0, List(5) { 5 }, 5, Feel.SOLID).first
        assertEquals(120.0, press.weight, 0.001)
    }

    @Test
    fun accessoriesGoUpAtTheTopOfTheirRange() {
        val later = start.plusDays(14)
        var s = log(fresh(), 1, "rdl", listOf(8, 8, 8))
        s = Engine.finish(s, 1, later).state
        assertEquals(105.0, s.weights["rdl"]!!, 0.001)
        s = log(s, 1, "rdl", listOf(8, 7, 6))
        s = Engine.finish(s, 1, later).state
        assertEquals(105.0, s.weights["rdl"]!!, 0.001)

        var p = log(fresh(), 5, "lateral", listOf(15, 15, 15))
        p = Engine.finish(p, 5, later).state
        assertEquals(25.0, p.weights["lateral"]!!, 0.001)
    }

    @Test
    fun everyFifthRegularWeekIsADeload() {
        val s = allRegular(fresh(), start)
        assertFalse(Engine.isDeload(s, start.plusWeeks(3)))
        val week5 = start.plusWeeks(4).plusDays(2)
        assertTrue(Engine.isDeload(s, week5))
        assertEquals(0, Engine.weeksToDeload(s, week5))
        val p = Engine.prescription(ex("squat"), s.copy(lifts = s.lifts + (Lift.SQUAT to LiftState(Phase.REGULAR, 200.0, 4))), week5)
        assertEquals(3, p.sets)
        assertEquals(180.0, p.weight!!, 0.001)
    }

    @Test
    fun deloadWorkoutsDoNotChangeWeights() {
        val s0 = allRegular(fresh(), start)
        val week5 = start.plusWeeks(4)
        var s = log(s0, 1, "squat", List(3) { 3 }, weight = 40.5)
        s = log(s, 1, "rdl", List(2) { 8 })
        val done = Engine.finish(s, 1, week5).state
        assertEquals(s0.lift(Lift.SQUAT), done.lift(Lift.SQUAT))
        assertNull(done.weights["rdl"])
        assertTrue(done.sessions.first().deload)
    }

    @Test
    fun noDeloadDuringRampInUnlessAsked() {
        val s = fresh()
        assertFalse(Engine.isDeload(s, start.plusWeeks(4)))
        val asked = Engine.toggleDeload(s, start.plusDays(2))
        assertTrue(Engine.isDeload(asked, start.plusDays(4)))
        assertFalse(Engine.isDeload(asked, start.plusDays(8)))
    }

    @Test
    fun lastLiftLeavingRampInStartsTheRegularCount() {
        var s = fresh()
        for (l in listOf(Lift.SQUAT, Lift.BENCH, Lift.DEADLIFT)) s = Engine.setLift(s, l, LiftState(Phase.REGULAR, 135.0), start)
        assertNull(s.regularSince)
        s = log(s, 5, "press", List(5) { 5 }, weight = 95.0, feel = Feel.HARD)
        val later = start.plusDays(20)
        s = Engine.finish(s, 5, later).state
        assertEquals(later, s.regularSince)
        assertEquals(6, Engine.nextDay(s))
    }

    @Test
    fun finishingSavesTheSessionAndClearsItsDraft() {
        var s = log(fresh(), 3, "intervals", listOf(1, 1, 1, null, null, null, null, null))
        s = Engine.finish(s, 3, start).state
        assertEquals(1, s.sessions.size)
        assertEquals("3 of 8 rounds", Engine.describe(s.sessions.first().entries.first()))
        assertFalse(Engine.hasDraft(s, 3))
        assertEquals(3, s.lastDay)
    }

    @Test
    fun tappingASetCyclesDownThenClears() {
        assertEquals(5, Engine.cycle(null, 5))
        assertEquals(4, Engine.cycle(5, 5))
        assertEquals(0, Engine.cycle(1, 5))
        assertNull(Engine.cycle(0, 5))
    }

    @Test
    fun plateMath() {
        assertEquals("Empty bar", Engine.plateText(45.0))
        assertEquals("Per side: 45", Engine.plateText(135.0))
        assertEquals("Per side: 45 + 25", Engine.plateText(185.0))
        assertEquals("Per side: 25 + 2.5", Engine.plateText(100.0))
        assertEquals("Per side: 45 + 45 + 25 + 2.5", Engine.plateText(280.0))
    }

    @Test
    fun timesParse() {
        assertEquals(1110, Engine.parseTime("18:30"))
        assertEquals(1080, Engine.parseTime("18"))
        assertNull(Engine.parseTime("18:75"))
        assertNull(Engine.parseTime(""))
        assertEquals("18:30", Engine.mmss(1110))
    }
}
