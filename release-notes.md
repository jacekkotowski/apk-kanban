Little Kanban 0.3.0-alpha2: a friendlier swipe (from alpha1, which was not published as a release) and faster capture with the calendar. Everything else is as in 0.2.0-beta1.

**Swipe (since alpha1)**
- A swipe means something, by the role of the column. On a Doing card: right finishes it, left puts it back in Later, a long swipe left moves it to Waiting. Later or Waiting cards swiped right go to Doing; a Finished card swiped left is reopened. It does exactly what the matching button does, with the same questions and Undo.
- A quick flick is enough, slightly diagonal thumb swipes count, a word shows behind the card (no red), a short haptic tick marks each threshold, and the Doing screen has the same swipe.

**New in this release**
- **Share to Little Kanban:** in any app (browser, Gmail, notes) use Share and pick Little Kanban. The first line becomes the card title, the rest (links, more lines) its note. The card goes to the top of Later and a small "Added to Later" shows; you stay in the app you shared from.
- **Add to Later shortcut:** press and hold the app icon, choose Add to Later. A one-field sheet opens with the keyboard up.
- **Note a thought:** while a focus runs, the running card has a Note a thought button. Type and save: a card goes to the top of Later with "Noted during a focus on ...". The timer is not touched.
- **Plan in calendar** (card, More...): opens your calendar app's new-event screen with the title, first step and note filled in, at the next free quarter hour that fits 25 minutes. You set the real time and save there. Nothing is stored in Little Kanban. If the phone has no calendar app the bar says so.
- **Free time from your calendar (off by default):** menu, "Show free time from my calendar". Android asks to let the app read the calendar; if you refuse, the switch stays off. The Doing screen then shows one quiet line ("Free until 14:00 · 50 min", "In a calendar event until 14:30", "Free for the rest of today") and the Start choice highlights 10, 25 or 50 minutes to fit. Only the times of events are read, never titles. All-day events, events marked free and events you declined are ignored. Nothing blocks you either way.
- Still no internet permission. The new permission is the optional calendar read.

**What to try on the phone**
- Share from the browser and from Gmail: does the title look right, are the link and the extra lines in the note?
- Does the shortcut show when you hold the icon, and does the keyboard come up on its own?
- Does Plan in calendar open Google Calendar (or yours) filled in, with a sensible start time?
- With the switch on and a real calendar: is "Free until" right with a declined, an all-day, a "free" and two overlapping events?
- Does the swipe feel right (thresholds, the tick)? See the alpha1 questions in PLAN.md section 10.

**Not tested on a phone.** The new code was tested on a PC (splitting shared text, free time arithmetic, the new screens in a desktop browser) and in an Android emulator: sharing "Buy stamps" and finding the card in Later, the card panel. Not tested: the calendar permission dialog and reading a real calendar, Plan in calendar with a real calendar app, the shortcut and the keyboard coming up from it, sharing from real apps, the swipe feel under a real thumb, TalkBack.
