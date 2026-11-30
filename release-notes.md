Little Kanban 0.2.0-alpha4 — a calmer app: it shows the next step, not the whole pile.

Why: the app is meant for someone who gave up on bloated organizers and gets discouraged easily. So it now opens on one screen that asks "what is the one thing to do now?" and never scolds: no streaks, no scores, no overdue, no red.

What changed (built in CI; the emulator test upgrades from alpha3 keeping a card, then adds a card on the Doing screen, starts a 10 minute focus, checks the header chip, stops it and opens the board):
- The app opens on **Doing**. It shows up to three cards. The first is large, with its first step under the title and one big Start. Start offers 10 min, 25 min, 50 min or Stopwatch, with 10 first ("just start"). The other two are smaller. More than three: a quiet line "2 more in Doing". Nothing in Doing: "Pick one thing to do", the top five cards of Later to tap into Doing, and "Add something".
- A running focus shows on its Doing card with Pause and Stop.
- One quiet line "Today: 3 finished · 1 h 20 min focused" and one line of links "Later 47 · Waiting 2 · Finished today 3" that open the board at that column.
- The icon in the header switches between Doing and the full board. The board, swipes, drag, Undo and the focus timer work as in alpha3.
- First step: starting a card that has none asks once, "What is the first 10-minute step?" (type one, or Skip). It shows under the title and can be edited in the card panel.
- The card panel is slimmer: title, first step, note, then Start, Finish ✓ and More…. More… holds everything else (previous and next column, up, down, Later, Wait, Move to…, Archive, the focus sessions).
- New words, so no two look alike: Later, Doing, Waiting, Finished (before: Backlog, Do Now, Blocked, Done). On an upgrade a column is renamed only if its name is still the old default; a name you changed is not touched.
- Later cards nobody touched for 30 days fold into "Someday (N)" at the end of Later; tap to unfold. Nothing is moved or deleted.
- A focus stopped before its target is simply logged as work: "12 min focused".
- Database schema is now version 3 (a first-step column on cards). Everything from alpha3 stays.

What does not work yet: splitting cards, families, statistics, export and backup.

Not tested on a real phone. Not tested: how the Doing screen feels in daily use, the Someday fold on real old data (its rule is unit-tested, the emulator has no 30-day-old card), the swipe, grip and long-press thresholds (still first guesses), the alarm with the screen off, the notification permission dialog on Android 13+, a reboot or a whole night during a focus.
