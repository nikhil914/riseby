# RiseBy

An Android alarm clock built around one job: getting you to the office on time.

Type when you need to be up, or when you need to be somewhere, in plain words. RiseBy works out the wake time, rings at full volume, lets you snooze only as long as you can afford, and once you've proved you're awake it stays quiet for the rest of the morning.

## Features

- **Deadline in any form.** `7:15`, `730`, `6am`, `half past 7`, `in 8 hours`, `tomorrow 6`, `mon wed fri 6:30`, `7:15 weekdays`. Arrival deadlines like `office by 9:30` or `meeting at 10 tomorrow` subtract your commute and getting-ready time (defaults 30 + 45 min, overridable inline: `office 9:30 commute 40m ready 20m`). `leave at 8` subtracts only getting-ready time.
- **Always full volume.** The alarm stream is forced to maximum while ringing and pushed back up every second if lowered. Volume keys are ignored on the alarm screen. Your volume is restored afterwards. Rings through silent mode, vibrates too, and falls back to a built-in tone if the chosen sound can't play.
- **Bounded snooze.** Per alarm length and count (default 3 x 5 min). Snooze is refused once it would make you late for the deadline.
- **Prove you're awake.** Solve math problems (count and difficulty per alarm) to turn the alarm off.
- **Wake-up check.** A few minutes after you turn it off, one tap is needed within 60 seconds or the full alarm comes back.
- **Then silence.** Once you confirm you're awake, nothing else rings for that morning. Repeating alarms move on to the next day, one-off alarms switch off.
- **Already up?** 30 minutes before an alarm, a notification lets you turn that one occurrence off.
- **Sleep tab.** Best bedtimes in 90 minute cycles, "going to sleep now" with a dim bedside clock, quick 20/30/90 minute naps, and an optional bedtime reminder.
- **Reliability checks.** Settings shows anything that could stop an alarm (notifications, exact alarms, full-screen permission, battery optimisation) with a fix button, plus a 10 second test alarm.

## Build

```
./gradlew :core:test :app:assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. CI builds the same on every push to `main` and uploads it as an artifact.

Release builds run on `v*` tags or manually. To sign them, add repository secrets `RISEBY_KEYSTORE_BASE64`, `RISEBY_KEYSTORE_PASSWORD`, `RISEBY_KEY_ALIAS` and `RISEBY_KEY_PASSWORD`.

## Project layout

- `core/`: plain Kotlin. Deadline parser, schedule and snooze rules, wake session state machine, math problems, sleep cycles. Unit tested.
- `app/`: Android app (Jetpack Compose). Scheduling with `AlarmManager.setAlarmClock`, a foreground service for sound, and the alarm, wake-up check, alarm list, sleep and settings screens.
- `docs/RESEARCH.md`: review of similar apps and the feature choices.
- `docs/SPEC.md`: the full build specification.

## Privacy

RiseBy has no internet access, accounts, ads or analytics. Everything stays on the phone. Policy: https://nikhil914.github.io/riseby/privacy/
