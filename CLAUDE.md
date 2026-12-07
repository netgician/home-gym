# Home Gym: notes for making changes

Native Android app (Kotlin, Compose) for Adrian's 6-day home gym plan. He installs it on a Pixel 10 Pro and updates from inside the app.

## Releasing

- Releases come only from `version.txt`. To ship a change, raise it (1.0.0 -> 1.0.1) in the same push. Pushes that don't change it run tests only.
- The release job signs with the key in `signing/release.jks.enc`, opened by the `SIGNING_PASSWORD` secret. Never delete, regenerate or re-encrypt that file, and never change `applicationId` (`com.netgician.homegym`). Either one stops updates from installing over the app, and the only way back is an uninstall that loses his workouts.
- The release asset must stay named `home-gym.apk` with tag `vX.Y.Z`; `Updater.kt` looks for exactly that.

## Update notice

- "An update is ready" is never stored. `Updates.available()` compares the last release GitHub showed (`latestRelease`) with `BuildConfig.VERSION_CODE` every time it's shown, so the notice can't outlive the install (the garden app had that bug). Keep it that way; `UpdateRulesTest` covers it.

## Workout data

- Everything is in `gym.json` (`Store.kt`). An update must still read files written by older versions: add new fields with defaults, never rename or remove keys, never change what an existing key means. If a file can't be read, `Store` keeps a copy (`gym-unreadable-*.json`) before starting fresh.

## Timers

- `TimerPlans.kt` (plain Kotlin, tested) says what each timer does: rest, holds per side, intervals, warm-up countdowns. `Timers.kt` runs one countdown at a time plus the circuit stopwatch.
- An alarm-clock alarm (`setAlarmClock`, which Android never delays) wakes `TimerReceiver` at the end of every phase so timers work with the screen off (his Pixel turns the screen off whenever he looks away). The buzz is a direct vibration marked as an alarm, not the notification's, so background limits and notification cooldown don't mute it. The open screen also calls `Timers.catchUp`. `catchUp` only acts on phases that are over, so the two never double up. Keep all phase changes going through it.

## Rules and tests

- The plan is in `Program.kt`; its rules in `Engine.kt`. Both are plain Kotlin with tests in `app/src/test`. Add or update a test with every rule change; CI runs them before building, and a failing test stops the release.
- The plan also lives in his Claude doc "6-Day Home Gym Plan". Keep the two in step when the plan changes.
