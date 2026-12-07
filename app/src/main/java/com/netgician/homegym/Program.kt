package com.netgician.homegym

/** The 6-day plan: four barn days with the barbell, two house days with kettlebells and the treadmill. */
object Program {

    private const val CANT_GET_5 =
        "Can't get 5 yet? Do what you can, then one slow lowering rep: jump to the top and take 5 seconds to come down."

    // Done on Day 4 and Day 5 while squat and bench are in the ramp-in,
    // so those two lifts come up twice a week.
    private val squatSecond = Exercise(
        id = "squat-2", tag = "2", name = "Back squat", kind = Kind.MAIN,
        sets = 3, rampSets = 3, repLo = 5, repHi = 5, restSec = 120, lift = Lift.SQUAT, gear = Gear.BARBELL,
        note = "Ramp-in: back squat instead of front squat, so squat comes up twice a week.",
    )
    private val benchSecond = Exercise(
        id = "bench-2", tag = "2", name = "Bench press", kind = Kind.MAIN,
        sets = 3, rampSets = 3, repLo = 5, repHi = 5, restSec = 120, lift = Lift.BENCH, gear = Gear.BARBELL,
        note = "Ramp-in: flat bench instead of incline, so bench comes up twice a week.",
    )

    val days: List<Day> = listOf(
        Day(
            1, "Lower A", "Squat", Place.BARN, "40–45 min",
            listOf(
                Exercise(
                    id = "squat", tag = "1", name = "Back squat", kind = Kind.MAIN,
                    sets = 5, rampSets = 5, repLo = 3, repHi = 5, restSec = 150, lift = Lift.SQUAT, gear = Gear.BARBELL,
                    note = "Heavy; 1–2 reps left in the tank. Safety pins just below the bottom of the squat.",
                ),
                Exercise(
                    id = "rdl", tag = "2", name = "Romanian deadlift", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 6, repHi = 8, restSec = 90, gear = Gear.BARBELL, increment = 10.0, startWeight = 95.0,
                    note = "Slow on the way down, bar to mid-shin.",
                ),
                Exercise(
                    id = "split-squat", tag = "3a", name = "Bulgarian split squat", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 8, repHi = 8, unit = "per leg", gear = Gear.PLATE, startWeight = 25.0,
                    note = "Plate at your chest, rear foot on the bench. Straight into 3b.",
                ),
                Exercise(
                    id = "knee-raise", tag = "3b", name = "Hanging knee raise", kind = Kind.BODYWEIGHT,
                    sets = 3, repLo = 10, repHi = 15, restSec = 75,
                    note = "No swinging. Rest after the pair.",
                ),
            ),
        ),
        Day(
            2, "Upper A", "Bench", Place.BARN, "45 min",
            listOf(
                Exercise(
                    id = "bench", tag = "1a", name = "Bench press", kind = Kind.MAIN,
                    sets = 5, rampSets = 5, repLo = 3, repHi = 5, restSec = 90, lift = Lift.BENCH, gear = Gear.BARBELL,
                    note = "Heavy; alternate sets with pull-ups. Safety pins set just above your chest.",
                ),
                Exercise(
                    id = "pull-up", tag = "1b", name = "Pull-up", kind = Kind.BODYWEIGHT,
                    sets = 5, repLo = 5, repHi = 8, restSec = 90,
                    note = "$CANT_GET_5 Once 5 × 8 is easy, add a plate on a dip belt.",
                ),
                Exercise(
                    id = "row", tag = "2", name = "Barbell row", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 8, repHi = 10, restSec = 90, gear = Gear.BARBELL, startWeight = 65.0,
                    note = "Torso near parallel, pull to lower ribs.",
                ),
                Exercise(
                    id = "push-up", tag = "3a", name = "Push-up, feet on bench", kind = Kind.BODYWEIGHT,
                    sets = 3, repLo = 10, repHi = 10, openEnded = true,
                    note = "Stop each set 2 reps short of failure. Straight into 3b.",
                ),
                Exercise(
                    id = "curl", tag = "3b", name = "Barbell curl", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 10, repHi = 12, gear = Gear.BARBELL, startWeight = 45.0,
                    note = "Strip the bar down after rows. Straight into 3c.",
                ),
                Exercise(
                    id = "triceps", tag = "3c", name = "Plate overhead triceps extension", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 12, repHi = 15, restSec = 75, gear = Gear.PLATE, startWeight = 25.0,
                    note = "Hold the plate with both hands behind your head. Rest after the set.",
                ),
            ),
        ),
        Day(
            3, "Conditioning", "Treadmill and core", Place.HOUSE, "30 min",
            listOf(
                Exercise(
                    id = "d3-warmup", tag = "", name = "Warm-up, 5 min: easy walk building to a light jog", kind = Kind.CHECK,
                    timerSec = 300,
                ),
                Exercise(
                    id = "intervals", tag = "", name = "Intervals, 16 min", kind = Kind.ROUNDS, sets = 8,
                    workSec = 60, easySec = 60, workLabel = "Fast run", easyLabel = "Easy walk",
                    note = "Each round: 1 min fast run, 1 min easy walk. Start the timer once the belt reaches speed; " +
                        "it buzzes at every switch and ticks off each round. " +
                        "To skip the speed changes, do the hard minute off the treadmill as 50 lb KB swings.",
                    easyNote = "Easy jog instead of hard runs this week.",
                ),
                Exercise(
                    id = "carries", tag = "", name = "Carries and core", kind = Kind.ROUNDS, sets = 3, restSec = 60,
                    items = listOf(
                        "Suitcase carry, 50 lb KB in one hand: 40 steps, then switch hands",
                        "Turkish get-up, 25 lb KB: 2 per side (learn it with no weight first)",
                        "Dead bug: 10 per side",
                    ),
                    note = "60 s rest between rounds.",
                ),
                Exercise(
                    id = "d3-cooldown", tag = "", name = "Cool-down, 1–2 min: slow walk", kind = Kind.CHECK,
                    timerSec = 120,
                ),
            ),
        ),
        Day(
            4, "Lower B", "Deadlift", Place.BARN, "40–45 min",
            listOf(
                Exercise(
                    id = "deadlift", tag = "1", name = "Deadlift", kind = Kind.MAIN,
                    sets = 4, rampSets = 3, repLo = 3, repHi = 5, restSec = 150, lift = Lift.DEADLIFT, gear = Gear.BARBELL,
                    note = "Heavy; reset your grip and brace each rep.",
                ),
                Exercise(
                    id = "front-squat", tag = "2", name = "Front squat", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 6, repHi = 8, restSec = 90, gear = Gear.BARBELL, startWeight = 65.0,
                    note = "Elbows high, torso upright.",
                    rampSwap = squatSecond,
                ),
                Exercise(
                    id = "lunge", tag = "3a", name = "Barbell reverse lunge", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 8, repHi = 8, unit = "per leg", gear = Gear.BARBELL, startWeight = 45.0,
                    note = "Bar on your back, taken from the rack. Straight into 3b.",
                ),
                Exercise(
                    id = "calf", tag = "3b", name = "Barbell calf raise", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 12, repHi = 15, gear = Gear.BARBELL, increment = 10.0, startWeight = 95.0,
                    note = "Balls of your feet on a plate, full stretch at the bottom. Straight into 3c.",
                ),
                Exercise(
                    id = "side-plank", tag = "3c", name = "Side plank", kind = Kind.TIMED,
                    sets = 3, repLo = 30, repHi = 45, unit = "s per side", restSec = 75, perSide = true,
                    note = "Use Start to time each set: it counts both sides, ticks the set off, then starts your rest.",
                ),
            ),
        ),
        Day(
            5, "Upper B", "Overhead press", Place.BARN, "45 min",
            listOf(
                Exercise(
                    id = "press", tag = "1a", name = "Overhead press", kind = Kind.MAIN,
                    sets = 5, rampSets = 5, repLo = 3, repHi = 5, restSec = 90, lift = Lift.PRESS, gear = Gear.BARBELL,
                    note = "Standing. Heavy; alternate sets with chin-ups.",
                ),
                Exercise(
                    id = "chin-up", tag = "1b", name = "Chin-up", kind = Kind.BODYWEIGHT,
                    sets = 5, repLo = 6, repHi = 10, restSec = 90,
                    note = "Palms facing you. $CANT_GET_5 Once 5 × 10 is easy, add a plate on a dip belt.",
                ),
                Exercise(
                    id = "incline", tag = "2", name = "Incline bench press", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 8, repHi = 10, restSec = 90, gear = Gear.BARBELL, startWeight = 65.0,
                    note = "Bench at about 30°.",
                    rampSwap = benchSecond,
                ),
                Exercise(
                    id = "inverted-row", tag = "3a", name = "Inverted row", kind = Kind.BODYWEIGHT,
                    sets = 3, repLo = 10, repHi = 12,
                    note = "Empty bar racked at hip height; hang underneath and pull your chest to it. Straight into 3b.",
                ),
                Exercise(
                    id = "lateral", tag = "3b", name = "Plate lateral raise", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 12, repHi = 15, gear = Gear.PLATE, startWeight = 10.0,
                    note = "One plate in each hand, gripped by the edge; raise to shoulder height. Straight into 3c.",
                ),
                Exercise(
                    id = "plate-curl", tag = "3c", name = "Plate curl", kind = Kind.WEIGHTED,
                    sets = 3, repLo = 10, repHi = 12, restSec = 75, gear = Gear.PLATE, startWeight = 25.0,
                    note = "Hold the plate by its sides. Rest after the set.",
                ),
            ),
        ),
        Day(
            6, "Kettlebell circuit", "Full body", Place.HOUSE, "30 min",
            listOf(
                Exercise(
                    id = "d6-warmup", tag = "", name = "Warm-up, 3 min: brisk walk, then 10 KB halos", kind = Kind.CHECK,
                    timerSec = 180,
                ),
                Exercise(
                    id = "circuit", tag = "", name = "Circuit", kind = Kind.ROUNDS, sets = 5, restSec = 90, timed = true,
                    items = listOf(
                        "KB swing, 50 lb: 15",
                        "Double KB front squat, 25 lb pair: 10",
                        "Double KB push press, 25 lb pair: 8",
                        "Double KB bent-over row, 25 lb pair: 10",
                        "Push-up: 12–15",
                    ),
                    note = "90 s rest between rounds. Start the stopwatch with round 1 and stop it after round 5; try to beat the time next week.",
                    easyNote = "Still sore? Take a 20-minute walk instead.",
                ),
                Exercise(
                    id = "d6-cooldown", tag = "", name = "Cool-down, 5–10 min: easy treadmill walk at a pace you can talk at", kind = Kind.CHECK,
                    timerSec = 300,
                ),
            ),
        ),
    )

    fun day(number: Int): Day = days.firstOrNull { it.number == number } ?: days.first()

    /** Every exercise with its own weight, in plan order. */
    val weighted: List<Exercise> = days.flatMap { it.exercises }.filter { it.kind == Kind.WEIGHTED }

    val milestones: List<String> = listOf(
        "10 strict pull-ups",
        "5 chest-to-bar pull-ups (bar touches your upper chest)",
        "10 straight-bar dips (start on top of the bar, arms locked; lower until the bar touches your chest, press back up)",
    )
}
