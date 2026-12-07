# Home Gym

Your 6-day barn-and-house workout plan on your phone. It shows today's workout, logs your sets, and works out what to lift next time. No internet needed: nothing leaves the phone.

## Install on your phone

1. On your phone, open this repo's **Releases** page (signed in to GitHub in the browser or the GitHub app).
2. Tap the newest `HomeGym-N.apk` to download it, then open it.
3. If Android asks, allow your browser to install apps, then tap **Install**.
4. If Play Protect warns about an unknown app, choose **Install anyway**. This happens with any app that doesn't come from the Play Store.

Every push to `main` builds a new release. Install a newer one right over the old one; your workouts stay.

## Using it

- **Today** shows the next workout in order (Day 1 to 6, then around again). Tap a number to pick a different day.
- Tap a set circle when you finish a set: it fills in the target reps. Tap again to take a rep off, or press and hold to type the reps. Logging a set starts the rest timer; the phone buzzes when it's up.
- On squat, bench, deadlift and press during the first weeks, pick how the bar moved (Easy, Solid, Hard). That sets next session's jump, or moves the lift to the regular plan.
- Tap **Finish workout**. The app shows next time's weights.
- **Lifts** shows and adjusts every weight, moves a lift between easing-in and the regular plan, and turns on a deload week.
- **History** lists finished workouts. **Guide** has the whole plan.

## How it works

- `Program.kt` is the plan: days, exercises, sets, reps, rest and notes.
- `Engine.kt` holds the rules: easing-in jumps, the regular plan's add-a-rep progression, the 10% drop after two misses, deloads every 5th week, plate math.
- `Store.kt` keeps everything in one JSON file in the app's private storage. Android's own backup copies it with the phone's other app data.
- `app/src/test` checks the rules; the build runs those checks first.

## Building on a computer

```
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Needs JDK 17 and the Android SDK (Android Studio installs both).
