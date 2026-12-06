Little Kanban 0.3.0-alpha3: everything since 0.2.0-beta1 in one pre-release. The two earlier alphas of this line (a friendlier swipe, then faster capture with the calendar) were not published as releases, so they are all described here. Everything not mentioned is as in 0.2.0-beta1.

**Swipe**
- A swipe means something, by the role of the column. On a Doing card: right finishes it, left puts it back in Later, a long swipe left moves it to Waiting. Later or Waiting cards swiped right go to Doing; a Finished card swiped left is reopened. It does exactly what the matching button does, with the same questions and Undo.
- A quick flick is enough, slightly diagonal thumb swipes count, a word shows behind the card (no red), a short haptic tick marks each threshold, and the Doing screen has the same swipe.

**Capture**
- **Share to Little Kanban:** in any app (browser, Gmail, notes) use Share and pick Little Kanban. The first line becomes the card title, the rest (links, more lines) its note. The card goes to the top of Later and a small "Added to Later" shows; you stay in the app you shared from.
- **Add to Later shortcut:** press and hold the app icon, choose Add to Later. A one-field sheet opens with the keyboard up.
- **Note a thought:** while a focus runs, the running card has a Note a thought button. Type and save: a card goes to the top of Later with "Noted during a focus on ...". The timer is not touched.

**Calendar**
- **Plan in calendar** (card, More...): opens your calendar app's new-event screen with the title, first step and note filled in, at the next free quarter hour that fits 25 minutes. You set the real time and save there. Nothing is stored in Little Kanban. If the phone has no calendar app the bar says so.
- **Free time from your calendar (off by default):** menu, "Show free time from my calendar". Android asks to let the app read the calendar; if you refuse, the switch stays off. The Doing screen then shows one quiet line ("Free until 14:00 · 50 min", "In a calendar event until 14:30", "Free for the rest of today") and the Start choice highlights 10, 25 or 50 minutes to fit. Only the times of events are read, never titles. All-day events, events marked free, events you declined and calendars you have switched off are ignored. Nothing blocks you either way.

**Weekly review (new)**
- Menu, Weekly review, about 10 minutes, four pages with Back and Next and "2 of 4" at the top.
  1. Finished this week: how many things and how much focus time since Monday, with the titles. A week with nothing says so kindly. No comparison with other weeks.
  2. Waiting: each waiting card with what it waits on and for how many days. Back to Doing, Later or Keep waiting.
  3. Doing and next up: keep each Doing card or send it to Later; then pick up to 3 cards from Later for next week. The picked cards go to the top of Later, the first one you picked on top.
  4. Someday: cards nobody touched for 30 days. Let go archives one, "Let go of all" archives them all after a question. Archived cards stay in backups and exports. Here you also choose the review day (Sunday by default, or Off). Finish review closes it.
- On the review day and the day after, a quiet line "Weekly review · 10 min" with "Not now" shows at the foot of the Doing screen, when the last review is more than 5 days old. No notification, no warning colour. "Not now" hides it until tomorrow.
- Moves and archives in the review are the same as everywhere (each is one change in the history). Undo covers only the last single move, not the picked cards or "Let go of all".
- No new permission. Still no internet permission; the only optional permission is the calendar read.

**What to try on the phone**
- Share from the browser and from Gmail: does the title look right, are the link and the extra lines in the note?
- Does the shortcut show when you hold the icon, and does the keyboard come up on its own?
- Does Plan in calendar open Google Calendar (or yours) filled in, with a sensible start time?
- With the switch on and a real calendar: is "Free until" right with a declined, an all-day, a "free" and two overlapping events, and with a calendar switched off in the calendar app?
- Does the swipe feel right (thresholds, the tick)? See the questions in PLAN.md section 10.
- Open Weekly review from the menu: do the finished count and time match your week? Does picking three cards put them on top of Later in your order? Does the quiet line show on your review day (set it to today in page 4 to see it) and go away with Not now?
- Is the review a pleasant ten minutes, or too much? Say which page you skipped.

**Not tested on a phone.** The new code was tested on a PC (splitting shared text, free time arithmetic, the review rules including a clock-change day, the new screens in a desktop browser with a stand-in for the app) and in an Android emulator (sharing "Buy stamps", the card panel, the four review pages as screenshots). Not tested: the calendar permission dialog and reading a real calendar, Plan in calendar with a real calendar app, the shortcut and the keyboard coming up from it, sharing from real apps, the swipe feel under a real thumb, the review under a real thumb, TalkBack.
