# Home Gym

Your 6-day barn-and-house workout plan on your phone. It shows today's workout, logs your sets, and works out what to lift next time. Workouts stay on the phone; the app only goes online to check this repo's Releases for a new version.

## Install on your phone

1. On the phone, open this repo's **Releases** page and download `home-gym.apk` from the newest release.
2. Open the file. If Android asks, allow your browser to install apps, then tap **Install**.
3. If Play Protect warns about an unknown app, choose **Install anyway**. This happens with any app that doesn't come from the Play Store.

Do this once. After that, updates install from inside the app: a banner on **Today** says when a new version is ready, or go to **Guide > App updates > Check for updates**. The first time, Android asks you to let Home Gym install updates; allow it, then tap Install again. Your workouts stay.

## Release a new version

Releases are built and signed by GitHub Actions.

1. One time only: in the repo, go to **Settings > Secrets and variables > Actions > New repository secret**. Name it `SIGNING_PASSWORD` and give it a long password you choose.
   - **Save this password somewhere safe** (a password manager). Without it, future updates can't be signed and the phone won't accept them as updates.
   - The first release creates the signing key, encrypts it with this password, and saves it to `signing/release.jks.enc` on `main`.
2. Change the number in `version.txt` to the next version (for example `1.0.1`) and commit it to `main`. You can do this on github.com: open `version.txt`, tap the pencil, change the number, **Commit changes**.
3. The **Android** workflow tests the app, builds a signed `home-gym.apk`, and publishes it as release `v1.0.1`. The phone sees it the next time the app opens (it checks once a day) or when you tap **Check for updates**.

Version numbers look like `1.2.3`, the middle and last parts 0–99, and each one must be higher than the last. Pushes that don't change `version.txt` only run the tests.

The repo has to be **public** for the app to see new releases (GitHub only shows a private repo's releases to someone signed in). Only the code and the plan are in the repo; your workouts never leave the phone.

## Using it

- **Today** shows the next workout in order (Day 1 to 6, then around again). Tap a number to pick a different day.
- Tap a set circle when you finish a set: it fills in the target reps. Tap again to take a rep off, or press and hold to type the reps. Logging a set starts the rest timer.
- Timed exercises have their own timers: side plank holds (both sides, then rest), Day 3's intervals, warm-up and cool-down countdowns, and a stopwatch for the circuit. Timers buzz with the screen off, like an alarm, and with notifications allowed they show the time left on the lock screen. **Guide > Check the timer alerts** runs a 10-second test.
- On squat, bench, deadlift and press during the first weeks, pick how the bar moved (Easy, Solid, Hard). That sets next session's jump, or moves the lift to the regular plan.
- Tap **Finish workout**. The app shows next time's weights.
- **Lifts** shows and adjusts every weight, moves a lift between easing-in and the regular plan, and turns on a deload week.
- **History** lists finished workouts. **Guide** has the whole plan and app updates.

## How it works

- `Program.kt` is the plan: days, exercises, sets, reps, rest and notes.
- `Engine.kt` holds the rules: easing-in jumps, the regular plan's add-a-rep progression, the 10% drop after two misses, deloads every 5th week, plate math.
- `Store.kt` keeps everything in one JSON file in the app's private storage. Android's own backup copies it with the phone's other app data.
- `TimerPlans.kt` lays out each timer step by step; `Timers.kt` runs it, with an alarm at the end of each step so it works with the phone locked.
- `Updater.kt` checks GitHub Releases, downloads `home-gym.apk` and installs it. `UpdateRules.kt` decides whether a release is newer than the installed version; the "update ready" banner is worked out from that every time, so it disappears as soon as the update is installed.
- `app/src/test` checks the rules; every build runs those checks first.

## Building on a computer

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (Android Studio installs both).
