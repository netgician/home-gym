package com.netgician.homegym

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TimerPlansTest {
    private fun ex(id: String): Exercise = Program.days.flatMap { it.exercises }.first { it.id == id }

    @Test
    fun sidePlankHoldsBothSidesThenRests() {
        val spec = TimerPlans.hold(ex("side-plank"), day = 4, setIndex = 1, holdSec = 30)
        assertEquals(listOf("Get ready", "First side", "Switch sides", "Second side"), spec.phases.map { it.label })
        assertEquals(listOf(5, 30, 5, 30), spec.phases.map { it.seconds })
        assertEquals(1, spec.phases.last().marks)
        assertEquals(75, spec.restAfterSec)
    }

    @Test
    fun nothingHappensBeforeAPhaseEnds() {
        val rt = TimerPlans.start(TimerPlans.rest(90), now = 1_000)
        val adv = TimerPlans.advance(rt, now = 90_999)
        assertEquals(rt, adv.running)
        assertTrue(adv.ended.isEmpty())
    }

    @Test
    fun restEndsTheTimer() {
        val rt = TimerPlans.start(TimerPlans.rest(90), now = 0)
        val adv = TimerPlans.advance(rt, now = 90_000)
        assertNull(adv.running)
        assertEquals("Rest's up", TimerPlans.alertText(adv.ended.single()).first)
    }

    @Test
    fun aHoldTicksTheSetAndMovesToRest() {
        val spec = TimerPlans.hold(ex("side-plank"), day = 4, setIndex = 0, holdSec = 30)
        var rt: RunningTimer? = TimerPlans.start(spec, now = 0)
        // Get ready ends at 5 s.
        var adv = TimerPlans.advance(rt, now = 5_000)
        assertEquals("First side", adv.running!!.phase.label)
        assertEquals(35_000L, adv.running!!.phaseEndsAt)
        rt = adv.running
        // Phone locked for a while: catch up through switch and second side in one go.
        adv = TimerPlans.advance(rt, now = 71_000)
        assertEquals(listOf(Mark(4, "side-plank", 0)), adv.marks)
        assertEquals(TimerKind.REST, adv.running!!.spec.kind)
        assertEquals(70_000L + 75_000L, adv.running!!.phaseEndsAt)
        assertEquals("Set done: rest", TimerPlans.alertText(adv.ended.last()).first)
    }

    @Test
    fun intervalsTickEachRoundAndPickUpWhereYouLeftOff() {
        val e = ex("intervals")
        val all = TimerPlans.intervals(e, day = 3, rounds = 8, firstRound = 0, easyWeek = false)
        assertEquals(1 + 16, all.phases.size)
        assertEquals("Round 1 of 8: Fast run", all.phases[1].label)
        assertEquals("Round 1 of 8: Easy walk", all.phases[2].label)
        assertEquals((0 until 8).toList(), all.phases.mapNotNull { it.marks })

        val later = TimerPlans.intervals(e, day = 3, rounds = 8, firstRound = 5, easyWeek = true)
        assertEquals("Round 6 of 8: Easy jog", later.phases[1].label)
        assertEquals(1 + 6, later.phases.size)

        val adv = TimerPlans.advance(TimerPlans.start(all, now = 0), now = 5_000 + 16 * 60_000L)
        assertNull(adv.running)
        assertEquals(8, adv.marks.size)
    }

    @Test
    fun warmUpCountdownTicksTheStep() {
        val spec = TimerPlans.step(ex("d3-warmup"), day = 3)
        assertEquals("Warm-up", spec.title)
        assertEquals(300, spec.phases.single().seconds)
        val adv = TimerPlans.advance(TimerPlans.start(spec, now = 0), now = 300_000)
        assertEquals(listOf(Mark(3, "d3-warmup", 0)), adv.marks)
        assertNull(adv.running)
    }

    @Test
    fun testTimerRunsTenSeconds() {
        val adv = TimerPlans.advance(TimerPlans.start(TimerPlans.test(), now = 0), now = 10_000)
        assertNull(adv.running)
        assertEquals("Test timer: done", TimerPlans.alertText(adv.ended.single()).first)
    }

    @Test
    fun nextSkipsAheadWithoutWaiting() {
        val spec = TimerPlans.hold(ex("side-plank"), day = 4, setIndex = 0, holdSec = 30)
        val rt = TimerPlans.start(spec, now = 0)
        val adv = TimerPlans.skip(rt, now = 2_000)
        assertEquals("First side", adv.running!!.phase.label)
        assertEquals(32_000L, adv.running!!.phaseEndsAt)
    }

    @Test
    fun finishedTimersTickOffSetsInTheWorkout() {
        var s = GymState.fresh(LocalDate.of(2026, 12, 7))
        s = Engine.markDone(s, 3, "intervals", 2)
        assertEquals(listOf(null, null, 1), s.drafts[3]!!["intervals"]!!.reps)
        assertEquals(0, Engine.firstOpen(s.drafts[3]!!["intervals"]!!.reps, 8))
        s = Engine.markDone(s, 3, "intervals", 0)
        assertEquals(1, Engine.firstOpen(s.drafts[3]!!["intervals"]!!.reps, 8))
    }

    @Test
    fun holdsGrowFiveSecondsUpToTheTop() {
        val e = ex("side-plank")
        assertEquals(35, Engine.progressHold(e, 30, listOf(1, 1, 1)))
        assertEquals(30, Engine.progressHold(e, 30, listOf(1, null, 1)))
        assertEquals(45, Engine.progressHold(e, 45, listOf(1, 1, 1)))

        val start = LocalDate.of(2026, 12, 7)
        var s = Engine.withEntry(GymState.fresh(start), 4, "side-plank", Entry(reps = listOf(1, 1, 1)))
        s = Engine.finish(s, 4, start.plusDays(14)).state
        assertEquals(35, s.holds["side-plank"])
        assertEquals("3 × 35 s per side, building to 45 s", Engine.targetText(Engine.prescription(e, s, start.plusDays(14))))
    }
}
