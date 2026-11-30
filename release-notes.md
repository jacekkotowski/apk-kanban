Little Kanban 0.2.0-alpha3 — a focus timer that logs only time it measured.

What works (built in CI; the emulator test upgrades from alpha2 keeping a card, then starts a 25 minute focus and checks the header chip, then stops it):
- Tap a card, "Start focus": 25 min, 50 min or Stopwatch. While a focus is open a chip (mm:ss) shows in the header; tap it to open that card. The sheet has Pause / Resume and Stop. One focus at a time.
- A countdown that reaches its target stops and logs exactly the target; time after it is never logged. A stopwatch has no cap. Pausing keeps what was worked and a new stretch starts on Resume.
- The time is measured by the phone's monotonic clock, so changing the clock or time zone does not change it. After a reboot the wall clock is used. If the length cannot be known (the clock is earlier than the start), the session is marked "not sure" and adds 0 until you decide.
- A stopwatch nobody looked at for more than 3 hours is marked "not sure": "Keep 3 h 10 min" or "Set the real time". Every correction asks for a reason and keeps the old value in the history. The card sheet lists its focus sessions (date, minutes, status) with Edit.
- When a countdown ends with the app closed, a notification "Focus done" is posted (an inexact alarm, no special permission; Android 13+ asks for the notification permission at the first start). If the alarm is lost (reboot), the next app start still settles the log from the clocks.
- Moving a card with a running focus into a Blocked or Done column, or archiving it, asks "Stop and log N min?" (Stop and move / Move and keep running / Cancel), by swipe, buttons, "Move to…" and drag.
- After a finished countdown the sheet offers "Break 5 min": only a countdown in the settings, never written to the work log.
- Database schema is now version 2 (new columns on work sessions, a table of work intervals). Everything from alpha2 stays.

What does not work yet: splitting cards, families, statistics, export and backup. A focus does not show a running notification; the chip is only on the board.

Not tested on a real phone. Not tested: the alarm firing with the screen off, the notification permission dialog on Android 13+ (the emulator test grants it up front), a reboot during a focus, a focus left running overnight. The timing rules themselves are unit-tested on a PC with faked clocks. The swipe, grip and long-press thresholds from alpha2 are still first guesses.
