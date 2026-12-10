# Research: alarm apps for people who must not oversleep

Goal: an alarm that gets one person to the office on time. The user states a deadline in plain words, the alarm rings at full volume, snooze is allowed but bounded, and once the user proves they are awake the alarm stays silent for that morning.

## Apps reviewed

| App | What it does well | Where it falls short for this goal |
| --- | --- | --- |
| Alarmy | Dismiss "missions" (math, photo, QR/barcode, shake, steps, typing), chainable. Loud mode. "Wake-up check" that asks for a tap a few minutes after dismissal and rings again if ignored. | Many features behind a subscription. No idea of an office deadline; you still do the math for commute and prep yourself. |
| Sleep as Android | Smart wake in a window using sleep tracking, captcha dismissal, gentle ramp, very configurable, backup alarm if the main sound fails. | Overwhelming settings. Volume ramp is the opposite of "max sound all the time". Smart window can wake you earlier than planned. |
| Alarm Clock Xtreme | Snooze penalties: each snooze is shorter, math needed even to snooze. | Ads. No deadline awareness. |
| I Can't Wake Up! | Rotating dismiss tasks and a per-alarm task count, strong volume override. | Dated UI, no natural language input. |
| Turbo Alarm | Math, QR and sequence tasks, snooze limits. | Gradual volume by default. |
| AMdroid | Conditional alarms (workdays, calendar, weather), "pre-alarm" notification, "awake test". | Complex; calendar sync is overkill for one fixed office routine. |
| Google Clock / Samsung Clock | Reliable scheduling through the system alarm API, bedtime reminders, quick natural voice entry through the assistant. | Dismiss is one tap, so it is easy to turn off half asleep. Snooze is unlimited. |
| WalkUp | Steps required to dismiss. | Single mechanic. |

Sources: [bestforandroid.com list for heavy sleepers](https://bestforandroid.com/alarm-clock-apps/), [Alarmy 2026 comparison](https://alar.my/en/blog/best-alarm-apps-2026-compared), [Alarmy wake-up missions](https://alar.my/en/blog/alarmy-wake-up-mission), [Android exact alarm rules](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms).

## Patterns worth copying

1. **Prove you are awake before dismissing.** Math problems are the most universal mission: they need no camera, no QR code and no walking, and they work in the dark.
2. **Wake-up check.** A few minutes after dismissal the phone asks "still awake?". No answer in time means the full alarm comes back. This is the feature that actually stops "dismissed and fell asleep again".
3. **Bounded snooze.** A limit on snooze count, and no snooze past the point where you would be late.
4. **Pre-alarm "I'm already up".** If you wake before the alarm, dismiss it from a notification so it does not ring at all.
5. **Bedtime reminder and sleep cycle suggestions.** Planning bedtime from the wake time (90 minute cycles plus about 15 minutes to fall asleep).
6. **Reliability first.** Use `AlarmManager.setAlarmClock`, re-schedule after reboot and time zone changes, ring from a foreground service with a full-screen intent, and fall back to a built-in tone if the chosen sound fails.

## Patterns to skip

- Volume ramps and gentle wake: the user asked for maximum volume every time.
- Sleep tracking with the microphone, smart wake windows: they change the wake time, which works against a hard office deadline.
- Accounts, cloud sync, ads, analytics: not needed, and they make the privacy story worse.

## Suggestions for this app

1. **Deadline-first input.** One text box: "office by 9:30", "7:15 weekdays", "in 8 hours", "tomorrow 6am", "half past 7", "meeting at 10 tomorrow". If the phrase names an arrival (office, reach, meeting, work, be at), the app subtracts commute and getting-ready time (defaults 30 and 45 minutes, changeable, and overridable inline: "office 9:30 commute 40m").
2. **Always maximum volume.** Force the alarm stream to 100 percent when ringing, and push it back up every second if it is lowered. Vibrate too. Restore the previous volume after the morning is done.
3. **Math to dismiss, simple button to snooze.** Snooze is easy to reach so you do not fight the phone, but it is limited (default 3 x 5 minutes) and refused once it would cut into the deadline.
4. **Wake-up check, then silence.** Three minutes after a successful dismissal the phone asks for one tap within 60 seconds. Tap it and the morning is closed: nothing else rings for that occurrence. Miss it and the full alarm returns.
5. **"I'm already up" notification** 30 minutes before the alarm.
6. **Sleep tab.** Suggested bedtimes for the next alarm, a "going to sleep now" button that shows how much sleep you will get, a daily bedtime reminder, and quick naps.
7. **Health check screen** that shows any missing permission (notifications, exact alarms, full-screen alarms, battery optimisation) with a button to fix it, plus a 10 second test alarm.
8. **Android only, Kotlin and Jetpack Compose.** iOS does not let third-party apps force full volume or ring reliably in the background, so Android is the platform that can meet the requirements.
