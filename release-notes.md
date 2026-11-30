Little Kanban 0.2.0-beta1 — a small, calm, offline Kanban for one person. This is the complete 0.2 app, ready to try on a phone.

**What the app does**
- It opens on Doing: up to three cards, the first one large. Nothing else is on the screen except a short line under the cards (Later, Waiting, Finished today). Tap a card to open it; the icon at the top shows the full board.
- Start a focus on a card: 10 minutes first, or 25, 50 or a stopwatch. A card with no first step asks once for a first small step (you can skip). The time on the card is the time you really worked; stopping early is fine and is logged as "12 min focused", never as a failure. A focus that ends while the phone sleeps gives one quiet notification. A break is offered after a countdown, never started by itself and never counted as work.
- Columns have roles: Later, Doing, Waiting, Finished. Rename them, reorder them, add more, set an advisory limit for Doing.
- Move a card by a sideways swipe, by holding and dragging, or by the buttons in its card (Previous and Next column, Up, Down, Move to...). The first three cards of Doing show their order as #1, #2, #3. Every change can be undone for four seconds.
- Moving a card to Waiting asks, quietly, what it waits on. Later cards untouched for 30 days fold into "Someday (n)": a view only, nothing is moved or deleted.
- Split a big card into steps (type them, or paste lines from Claude with Copy prompt). Steps get a family colour and letter; the parent shows "2/5" and its next step, and offers to finish when all steps are finished.
- Statistics (menu): focus time, finished, doing now, waiting now, typical time to finish and a table by family, for Today, Week, Month or All. "More numbers" holds the rest. No scores, no streaks, no comparisons. At most one quiet adviser note appears under the Doing cards, always with "Not now".
- Backup and export (menu): a backup file of everything and Restore from it, the board as a Markdown page, and focus sessions, work intervals and card events as CSV. Files are saved where you choose, with Android's own file dialog. In CSV, text starting with = + - or @ gets a leading apostrophe so a spreadsheet does not run it.
- Pinch to make cards smaller (stripe and title only) or larger (adds the first line of the note, or the card's focus total). The text follows the phone's font size setting.
- Dark theme, reduced motion, screen readers: every gesture has a button, every control has a name, cards read "#1, Write report, in Doing, 2 of 5 steps finished", sheets keep focus and give it back. "How it works" in the menu explains the app in one short screen.
- Nothing leaves the phone: no account, no internet permission, no libraries, no analytics.

**Limits you should know**
- Undo keeps one change and lives in memory: if Android closes the app within those four seconds, it is gone. Adding a card or splitting clears it.
- A column counts as Doing, Waiting or Finished by the role it has now; earlier roles are not stored.
- Changing a column's role does not change cards already in it. The Doing limit is advice only.
- The swipe, drag and hold thresholds are guesses.
- Only the first board exists, and only English.

**Not yet tested on a real phone.** Everything was tested on a PC (all the rules, the numbers, backup and restore text, CSV) and in an Android emulator (install, upgrade from 0.2.0-alpha6, add, focus, split, statistics, How it works, font size 1.5, dark theme). Not tested on a phone: the file dialogs and restoring into the real database, the alarm and notification with the screen off or after a reboot, the Android 13 notification question, swipe and drag against column scrolling, pinch, a phone's real font and screen-reader settings (TalkBack), and the look of everything on a real screen.
