# RiseBy: build specification

This is the full brief the app was built from. It can be followed from an empty folder.

## Brief

Build an Android app called **RiseBy** whose only job is to get one person out of bed in time for the office.

### Platform and stack

- Kotlin, Jetpack Compose with Material 3, single activity for the main UI plus dedicated activities for ringing and the wake-up check.
- minSdk 26, targetSdk and compileSdk 36. Package `io.github.nikhil914.riseby`.
- Two Gradle modules:
  - `:core`: pure Kotlin/JVM, no Android imports. Holds the deadline parser, schedule math, snooze policy, wake session state machine, math challenge generator and sleep cycle helper. Fully unit tested.
  - `:app`: Android code. Depends on `:core`.
- Storage: JSON in SharedPreferences (`org.json`). No database, no network, no `INTERNET` permission, no analytics, no ads.
- Times use `java.time` in the device time zone.

### 1. Setting an alarm from a deadline

Home screen starts with one text field: "When do you need to be up?" with a live preview under it ("Rings Tue 07:45. Office 9:00 minus 30 min commute and 45 min getting ready.") and a Set button.

The parser in `:core` accepts, case-insensitive, any mix of:

- Clock times: `7`, `7:30`, `7.30`, `730`, `0730`, `19:30`, `7am`, `7:30 pm`, `noon`, `midnight`, `half past 7`, `quarter past 7`, `quarter to 8`.
- Lead-in words that change nothing: `wake me`, `up`, `at`, `by`, `before`, `alarm`, `set`.
- Relative: `in 20 min`, `in 1h 30m`, `in 2 hours`, `after 90 minutes`, `8 hours sleep`, `sleep 7.5h`.
- Day: `today`, `tomorrow`, `tonight`, weekday names and 3-letter short forms (`mon`, `next friday`).
- Repeat: `weekdays`, `mon-fri`, `every day`, `daily`, `weekends`, or a list like `mon wed fri`.
- Arrival deadlines: if the text contains `office`, `work`, `reach`, `arrive`, `meeting`, `be at`, `be there`, `standup`, `shift`, or `leave`, the time is a deadline. Wake time = deadline minus commute minus getting-ready time. With `leave`, only getting-ready time is subtracted.
- Inline overrides: `commute 40m`, `40 min commute`, `ready 30m`, `prep 20 min`.
- `am/pm` rules: a bare hour 1 to 6 without `am/pm` in an arrival deadline or a wake time is read as morning; if a one-shot time has already passed today it moves to tomorrow.

The parser returns the wake time of day, an optional one-shot date, the repeat days, the optional deadline, and a one-line human explanation, or an error message with examples.

### 2. Alarm list

Each alarm card shows the time, label, repeat days, deadline line, and next ring ("in 9 h 12 min"). Controls: on/off switch, "Skip next", edit sheet (time, repeat days, label, snooze length, max snoozes, number of math problems, difficulty, wake-up check on/off and delay), delete. A floating "Test alarm" in settings rings in 10 seconds.

### 3. Ringing

- Schedule with `AlarmManager.setAlarmClock` (shows the alarm icon in the status bar and survives Doze). Use `USE_EXACT_ALARM` on API 33+ and `SCHEDULE_EXACT_ALARM` below.
- The receiver starts a foreground service (type `mediaPlayback`) that:
  - holds a partial wake lock,
  - saves the current alarm stream volume and sets `STREAM_ALARM` to its maximum,
  - checks every second and puts the volume back to maximum if anything lowered it,
  - plays the chosen sound (default: system alarm sound) looping with `USAGE_ALARM`; if that fails, falls back to the default ringtone and then to a generated tone,
  - vibrates in a repeating pattern,
  - posts a high-priority alarm notification with a full-screen intent to the ring activity.
- The ring activity shows over the lock screen and turns the screen on. It shows the time, the label, and the deadline ("Leave by 8:15"). Back is blocked. Volume keys do nothing.
- Buttons: **Snooze** (shows how many are left) and **I'm up**.
- Ringing never stops on its own.

### 4. Snooze rules

- Default 5 minutes, max 3 snoozes, both per alarm.
- A snooze is refused if the next ring would be later than the latest safe wake time (deadline minus commute minus 10 minutes, if a deadline exists).
- When no snooze is left the button is disabled and says why.

### 5. Proving you are awake

- "I'm up" opens math problems (default 3, medium difficulty: two-digit addition and subtraction, single by two-digit multiplication). Sound keeps playing at full volume while solving. A wrong answer gives a new problem.
- After the last correct answer the sound stops and the volume is restored.
- **Wake-up check:** if enabled (default on, 3 minutes), a check is scheduled. At that time the phone shows a full-screen "Are you awake?" screen with short beeps and a 60 second countdown. Tap "I'm awake" and the session is closed. If the 60 seconds pass, the full alarm comes back (snooze still bounded by the same rules).
- **Once the user is confirmed awake, nothing rings again for that occurrence.** All pending snoozes and checks for it are cancelled and only the next occurrence (next repeat day) is scheduled. One-shot alarms switch off.

### 6. Already awake

30 minutes before an alarm, post a silent notification "Alarm at 07:45" with the action "I'm already up". Tapping it marks that occurrence as done; it will not ring.

### 7. Sleep tab

- Shows the next alarm and how long until it.
- Suggested bedtimes for that alarm: 6, 5 and 4 full 90-minute cycles plus 15 minutes to fall asleep.
- "Going to sleep now" button: shows the hours of sleep you will get before the next alarm and dims to a black bedside clock screen.
- Bedtime reminder: optional daily notification at (next wake time minus target sleep, default 7 h 30 min).
- Quick nap buttons: 20, 30 and 90 minutes (one-shot alarms with no deadline).

### 8. Settings

Default commute, default getting-ready time, snooze length, max snoozes, math problem count and difficulty, wake-up check delay, alarm sound (system ringtone picker), vibration on/off, bedtime reminder on/off and target sleep, a "Test alarm in 10 s" button, and a health check list with one fix button each for: notification permission, exact alarm permission, full-screen intent permission (Android 14+), battery optimisation exemption, and the alarm volume preview.

### 9. Reliability

- Re-schedule everything on `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`.
- If the phone rebooted while an alarm was ringing or snoozed and the session is not closed, ring again right away.
- Session state is stored so process death does not lose snooze count or the "awake" flag.
- Each pending intent has a stable request code per alarm and kind (ring, snooze, check, pre-alarm, bedtime).

### 10. Quality

- `:core` unit tests for parser cases, snooze limits, next trigger across days and DST-safe date math, and the session state machine.
- GitHub Actions: one job on `ubuntu-latest`, 20 minute timeout, runs `:core:test` and `:app:assembleDebug`, uploads the debug APK. Release build only on tags or manual runs. Cancel superseded runs.
- Privacy policy hosted at `https://nikhil914.github.io/riseby/privacy/`.
