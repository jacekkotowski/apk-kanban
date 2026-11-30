# Little Kanban v0.2 — plan

Brief: Jacek's `LITTLE_KANBAN_V02_CLAUDE_PLAN.md` (2026-11-30). Approved the same day, with my recommendation taken on every open question. This file holds the research, the decisions and the phases. "Evidence" = what a source says; "Decision" = our judgement.

## 1. Starting point (measured 2026-11-30)

- `jacekkotowski/apk-kanban` was empty. There was no v0.1 anywhere (repos, disk), so v0.2 starts fresh; "preserve v0.1" means nothing to migrate. The schema is versioned from the first build (`Db.VERSION = 1`).
- Built on Stash Reader's stack (`apk-news-reader`): no Gradle, WebView + vanilla JS, Java bridge, SQLite, `tests/run.sh` for Android-free classes, CI = tests → build → emulator smoke → release on tag.
- Reused from Stash: `Pinch.java` (zoom in 10 % steps, 70–170 %), `MainActivity.setUpPinch()` (ScaleGestureDetector over the WebView, anchor kept by `keepPlace/backToPlace`), inset handling for edge-to-edge, the 4-second Undo bar and pending/undo/commit pattern of `Swipes.java` (phase 2), swipe thresholds of `index.html` `swipeable()` (phase 2).
- Signing: new key in private `apk-signing-keys/apk-kanban/` (same policy as every other app). CI secrets `KEYSTORE_B64`, `KS_PASS`. Release certificate SHA-256 `19:C5:51:AE:65:9E:40:B9:2F:18:F3:2B:BE:4A:11:91:DB:DC:60:A5:6B:82:FA:EB:BC:61:46:02:96:F2:E9:44`; CI fails a tag signed with anything else.

## 2. Research (sources)

**Flow metrics.** Evidence: the Kanban Guide (2025.5) defines WIP as items started but not finished, throughput as items finished per unit of time, work item age as time from start to now, cycle time as time from start to finish; "started" and "finished" are whatever the Definition of Workflow says (https://kanbanguides.org/the-kanban-guide/2025.5/). Vacanti calls age "by far the most important" flow metric and says the most common cause of slow items is that they are too big (https://prokanban.org/blog/the-kanban-pocket-guide-chapter-6-the-basic-metrics-of-flow, https://prokanban.org/blog/the-kanban-pocket-guide-chapter-1-the-single-most-important-part-of-kanban). Little's Law holds only when its assumptions hold (stable WIP and age) — so not used here. Percentiles (85th) are preferred over averages for forecasts (https://kanbanwp.com/article/lead-time-vs-cycle-time/, a vendor blog). Lead time has no single authoritative endpoint (https://kanban.university/kanban-guide/).
Decision: started = first entry into an `active` or `blocked` column; finished = entry into a `done` column. Cycle time median + 85th percentile + n. Lead time = created → done. Blocked items stay WIP and keep ageing.

**Blocked work.** Evidence: Leopold and Philip define a blocker as an abnormal condition stopping already committed work, cluster blockers by cause (internal/external first) and count them in days (https://leanability.com/en/insights/2017/05/blocker-clustering-in-practice/). A consultancy argues for a blocked flag instead of a Blocked column, because a column loses the step and priority (https://www.valueglide.com/dont-have-a-blocked-column/).
Decision: the brief asks for a Blocked column, so we keep one (role `blocked`), but entering it records an optional impediment reason (`card_events.info`) so blockers can be clustered later. Trade-off noted: a single-step personal board loses little by using a column.

**Splitting.** Evidence: ProKanban's FIRST (Feedback, Independent, Right-sized, Small, Testable); cues for splitting are separate completion criteria and "and"/"or"/commas in a title (https://prokanban.org/blog/first). Decision: the split editor shows one hint line ("one verb, one result you can see"); the adviser may suggest splitting a card whose age passes the 85th percentile of cycle time.

**Gestures and accessibility.** Evidence: WCAG 2.2 SC 2.5.1 needs a single-pointer alternative to path gestures (https://www.w3.org/WAI/WCAG22/Understanding/pointer-gestures.html); SC 2.5.7 needs a non-drag alternative, and its own example is a Kanban card moved by tap + arrow (https://www.w3.org/WAI/WCAG22/Understanding/dragging-movements.html); SC 2.5.8 minimum target 24 px (https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html); Material 3 recommends 48 dp (https://m3.material.io/foundations/designing/structure). Trello on Android: long-press drag between lists plus a "Move" menu (https://support.atlassian.com/trello/docs/moving-cards-or-lists/); users report text selection fighting card drags (https://www.reddit.com/r/trello/comments/199lz92/). No source found on swipe-vs-scroll for Kanban — that part is design judgement, to be tested on the phone.

**Timers on Android.** Evidence: the wall clock can jump; `elapsedRealtime()` is monotonic, counts sleep, resets at boot (https://developer.android.com/reference/android/os/SystemClock). Exact alarms need `SCHEDULE_EXACT_ALARM`, denied by default for new installs on Android 14+; Google recommends inexact alarms; `setAndAllowWhileIdle()` fits "user action after a time, even in idle"; alarms are lost at shutdown (https://developer.android.com/develop/background-work/services/alarms, https://developer.android.com/about/versions/14/changes/schedule-exact-alarms). `POST_NOTIFICATIONS` is a runtime permission from Android 13, best asked on a user action (https://developer.android.com/develop/ui/views/notifications/notification-permission). Notifications can show a counting-down chronometer (`setUsesChronometer`, `setChronometerCountDown`, https://developer.android.com/reference/android/app/Notification.Builder). Foreground services need a declared type from Android 14; `shortService` lasts about 3 minutes (https://developer.android.com/develop/background-work/services/fgs/service-types). Play requires target API 36 for updates from 2026-08-31 (https://developer.android.com/google/play/requirements/target-sdk); targetSdk 36 cannot opt out of edge-to-edge (https://developer.android.com/about/versions/16/behavior-changes-16).
Decision: no foreground service, no exact-alarm permission (see §5).

**Claude models** (https://platform.claude.com/docs/en/about-claude/models/overview, checked 2026-11-30): `claude-opus-5-5`, `claude-sonnet-5-5`, `claude-haiku-5-5`, `claude-fable-5-2`. None is used inside the APK.

## 3. Decisions on the brief's questions

1. Vertical swipe = rank up/down only from a **grip zone** (right 48 px strip with ⋮⋮). Elsewhere a vertical move scrolls. Long-press 400 ms anywhere = drag.
2. "Do Now" = the column with role `active`. Priority is column-local and is the card order: #1 largest, #2–3 slightly smaller, a light tint; the rank number is shown too (not colour alone).
3. Swipe left/right = previous/next column with red/blue transient feedback. Default columns Backlog (backlog) · Do Now (active) · Blocked (blocked) · Done (done); names are editable, roles separate.
4. Timer presets 25 min, 50 min, stopwatch. A countdown stops and logs at its target. A break is offered, never started automatically; breaks are not work.
5. Moving a card with a running timer to Blocked/Done asks "Stop and log 12 min?" — never silent loss.
6. Splitting is manual, plus a "Copy prompt for Claude" button (no API in the APK).
7. When all children are done the parent's Done is suggested and confirmed.
8. Stats first row: focus time, completed, WIP, blocked now, median cycle time (n).
9. WIP limit 3 for Do Now, advisory only. Family colours: 8 fixed, accessible colours + the family's initial letter, so families differ without colour too.

## 4. Gesture model (phase 2)

State machine in JS (`gesture.js`, tested by node): `idle → candidate` on one-finger touchstart on a card. From candidate: |dy| > 10 px and |dy| > |dx| → `scroll` (hand back to the browser); |dx| > 10 px and |dx| > 1.5·|dy| → `swipe-h`; start inside grip zone and |dy| > 10 → `rank`; 400 ms without moving > 8 px → `drag`; a second finger anywhere → `cancelled` (pinch belongs to Java). `swipe-h` commits only if travel ≥ 30 % of card width on release (Stash threshold, to be tuned on the phone), else springs back. `rank` commits one step per 56 px. One gesture produces at most one mutation (drag: one move on drop). Columns scroll horizontally with scroll-snap only from headers and gutters; card swipes call `preventDefault` once in `swipe-h`. No move past the first or last column (no hidden archive at the edges). Every mutation shows Undo for 4 s. Card sheet (tap) offers the same actions as buttons: ← column, column →, Up, Down, Move to…, Start focus.

## 5. Timer and time logging (phase 3)

Design (Opus, 2026-11-30). The exact rules live in one Android-free class `Timer.java`; Db and the alarm receiver only store and call it.

**Schema v2** (`Db.VERSION = 2`, `onUpgrade` from 1 adds, never rewrites):
- `work_sessions` gains `run_wall` (wall ms when the current running stretch began, NULL when paused), `run_elapsed` (`SystemClock.elapsedRealtime()` at the same moment), `boot_count` (`Settings.Global.BOOT_COUNT` at the same moment), `last_seen_wall` (wall ms of the last time the app or alarm saw the session running). Existing v1 columns kept; `run_since_wall` in v1 is unused (no session was ever written by v1 builds).
- New `work_intervals(id, session_id, start_wall, end_wall, secs)`: one row per running stretch, closed on pause/stop/finish. Statistics (phase 5) sum `secs` of intervals, clipping by `start_wall`/`end_wall` to the period.

**States:** `active` (running) → `paused` ↔ `active`; any open state → `done` (countdown reached its target) or `stopped` (ended early by the user: a partial session, kept) or `uncertain` (needs the user). At most one `active`/`paused` row (unique partial index, already in v1). Every transition is one transaction.

**Measuring a running stretch** (`Timer.stretchMs(...)`):
1. Same boot (`boot_count` equal and `elapsedNow ≥ run_elapsed`): `elapsedNow − run_elapsed`. Immune to clock and time-zone changes, counts deep sleep.
2. Different boot (reboot happened): `wallNow − run_wall` if ≥ 0. If the wall clock is earlier than `run_wall`, the length is unknown → 0 and the session becomes `uncertain`.
3. A stretch's `end_wall` is always `start_wall + secs·1000`, so intervals never overlap or run backwards even when the clock was changed mid-stretch.

**Countdown (25 / 50 min):** total = `active_s` + stretch, capped at `planned_s`. When the cap is reached the session becomes `done` with the end at the moment the target was reached (`run_wall + remaining`), never later: unattended time after the target is not logged. **Stopwatch:** no cap; if on recovery it ran more than 3 h since `last_seen_wall` (no one looked), it becomes `uncertain`: the sheet asks "Still working? Keep 3 h 10 min / Set the real time", the choice is logged in `session_corrections`.

**Recovery** runs whenever the app opens or the alarm fires (`Timer.recover`, idempotent): finishes countdowns past their target, marks the uncertain cases, refreshes `last_seen_wall`. Duplicate stop / finish is a no-op (only open sessions change).

**Alarm:** `AlarmManager.setAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP, run_elapsed + remaining)` (no exact-alarm permission). Re-armed on resume and app start. The receiver (exported=false) calls recover and posts "Focus done: <card> · 25 min". Lost at reboot; the next app start recovers. No foreground service, no boot receiver.

**Notification:** channel "Focus timer"; `POST_NOTIFICATIONS` requested on Android 13+ the first time a session starts; refusing it changes nothing in the logs.

**Moves:** moving or archiving a card whose session is open into a `blocked` or `done` column asks "Stop and log 12 min?" — Stop and move / Move and keep running / Cancel. Moving to another column keeps the session.

**Break:** after `done`, the sheet offers "Break 5 min" — a plain countdown kept in prefs, never written to `work_sessions`.

**Corrections:** the card sheet lists the card's sessions; editing one writes `session_corrections(old_active_s, new_active_s, reason)` and updates `active_s`. Statistics use intervals for when work happened and add the correction difference at the session's end time.

**UI:** sheet button "Start focus" → 25 / 50 / Stopwatch. While open: a timer chip in the header (mm:ss, tap = open that card), Pause/Resume, Stop. The JS clock only displays; truth comes from Java each second while visible.

**Core tests** (`Timer`, sentences): same-boot stretch ignores a wall-clock jump forward or back; a reboot falls back to wall time; a wall clock earlier than the start marks uncertain; a countdown past its target logs exactly the target; pause/resume sums stretches; a stretch across midnight keeps its full length and splits correctly when clipped to days; duplicate stop changes nothing; a stopwatch unseen for over 3 h is uncertain; a stopwatch seen recently is not; recover is idempotent.

## 5b. Calm "Doing" design (Jacek, 2026-11-30: "Do it. Perhaps not done but being done. Be careful not to confuse.")

Why: the person this is for gave up on bloated organizers and gets discouraged. The app must show the next step, not the mountain, and never make him feel behind. Coaching judgement, not research; the one principle used is Personal Kanban's: see the work, limit work in progress.

**Words (no look-alikes).** "Do Now" and "Done" differ by two letters; they are renamed. Default columns: **Later** (backlog) · **Doing** (active) · **Waiting** (blocked) · **Finished** (done). Existing installs: a column is renamed only if its name is still the old default (Backlog, Do Now, Blocked, Done); a name the user changed is never touched. The words "done"/"Done" do not appear in the interface; use "Finished" / "finish". One verb per action everywhere: Start, Pause, Stop, Finish, Later, Wait.

**Home = Doing.** The app opens on a Doing screen, not the board:
- Up to 3 Doing cards, #1 large with its first step under the title and one big **Start** button (10 min "just start" · 25 · 50 · stopwatch; 10 is the first choice). #2–3 smaller with a small Start.
- More than 3 in Doing: one muted line "2 more in Doing" (tap = board). No warning colour.
- Empty Doing: "Pick one thing to do" + the top 5 of Later as tap-to-pull buttons + "Add something".
- Footer, one line of quiet links: **Later 47 · Waiting 2 · Finished today 3**; each opens the board at that column.
- One "today" line: "Today: 3 finished · 1 h 20 min focused". Nothing else: no streaks, no scores, no overdue, no red.
- A header icon switches between Doing and the full board (the board and its gestures stay as built).

**First step.** Starting a card that has no first step asks once: "What is the first 10-minute step?" (one field, Skip). Saved as the card's `next` (schema v3 column `cards.next_step TEXT`), shown under the title, editable in the card panel.

**Card panel, slimmer.** Title, first step, note; then three big buttons: **Start** · **Finish ✓** · **More…**. More… holds everything else that exists (previous/next column, up/down, Move to…, Wait, Later, Archive, sessions and corrections).

**Someday, without guilt.** Later cards with no event for 30 days are shown folded at the end of Later as "Someday (12)", tap to unfold. Nothing is moved or deleted; it is only a view.

**Stopping early is fine.** A focus stopped before its target is logged as work ("12 min focused"), never labelled failed or partial in the interface.

**Not in this step (later or never):** family colours (a parent shows "2/5" instead, phase 4), the adviser, the large statistics table (behind the menu, phase 5, three numbers first: focus time, finished, median days to finish), CSV (end).

## 6. Data model

Schema v1 (in `Db.onCreate`): `boards`, `columns(role, ord, wip_limit)`, `families(colour, name)`, `cards(column_id, rank, parent_id, family_id, title, note, created, started, done, archived)`, `card_events(type, from/to column, from/to rank, info)`, `work_sessions`, `session_corrections`, `prefs`. Later versions only add columns/tables. Backup = one JSON file of all tables (lossless, restorable); Markdown and CSV exports via the share sheet.

## 7. Statistics, adviser, backup and exports (phase 5) — exact definitions (Opus, 2026-11-30)

All rules live in one Android-free class `Stats.java` that takes plain rows (columns with roles, cards, card_events, work_sessions, work_intervals, session_corrections, now, the zone's day boundaries from `Calm`) and returns numbers. Db only reads rows and passes them. The page shows the numbers. Interface words follow §5b (Finished, Waiting, focused; no "done").

**Periods.** Today, Week (Monday 00:00 local to next Monday), Month (calendar month), All (from the first event). Boundaries are local midnights in the phone's current zone ([from, to)); a 23- or 25-hour day is whatever the zone says (use the `Calm` day helpers). Snapshot numbers say "now"; period numbers are clipped to the period.

**Card history from events.** A card's column at any time is rebuilt from its events in time order: `create` sets the column (to_col); `move` and `undo` set to_col; `archive` ends the card's presence at that time. A column's role is today's role (historic roles are not stored — known limit, written on the screen's info line).

**Actions.** A leaf = a card with no children. Only leaves count as actions (finished, WIP, cycle time, age). Parents never count; their own focus time still counts in focus time and in their family.

**Definitions.**
- *Started at* = first time the card entered an active or blocked column.
- *Finished at* = the last entry into a done column, if the card is in a done column now (or was when archived). A reopened card counts once, at its last finish; a card reopened and not finished again does not count.
- *Finished (period)* = leaves whose finished-at is in the period. Archived cards count.
- *Cycle time* = finished-at − started-at. A card that went to Finished without ever being started has no cycle time: it counts as finished but is left out of cycle time (n says how many had one). Show median and 85th percentile (nearest rank) and n; with n < 3 show only "n = 2".
- *Lead time* = finished-at − created.
- *Doing now (WIP)* = non-archived leaves in an active or blocked column now.
- *Age* = now − started-at for WIP cards; show the oldest and the median.
- *Waiting time* = time spent in blocked columns, clipped to the period; per card and per family.
- *Focus time* = sum of `work_intervals` clipped to the period, from sessions not `uncertain`; plus each session's corrections (new − old, summed) placed at the session's end time if that falls in the period. An `uncertain` session counts only after it is kept or corrected.
- *Focus sessions* = sessions ended in the period: "full" (reached target), "shorter" (stopped early), "stopwatch".
- *Flow efficiency (proxy)* = focus time of the period's finished leaves (all their time) / the sum of their cycle times; labelled "measured focus ÷ elapsed; a rough proxy".
- *Family progress* = finished leaves / all leaves of the family (archived unfinished leaves are left out).
- *Daily focus* (Week, Month) = focus minutes per local day, a row of small bars.

**Screen.** Behind ⋮ → Statistics. Period selector. First row: Focus time · Finished · Doing now · Waiting now · Median cycle time (n). Then one table by family: Family · Focus · Finished/total · Median cycle · Waiting time; "No family" row for loose cards. Then Daily focus bars. A "More numbers" fold: lead time, age (oldest, median), 85th percentile, flow efficiency proxy, sessions full/shorter/stopwatch. No scores, no streaks, no comparisons with other periods.

**Adviser** (local, deterministic, quiet). At most one note at a time, on the Doing screen under the cards, with "Not now". Each (rule, card) shows once until the card's state changes; dismissals kept in prefs.
1. Doing over its WIP limit → "Finishing one first usually helps." (once a day).
2. Three or more focus sessions on one leaf on two or more days without finishing → "Bigger than it looks? Split it into steps."
3. A card in Waiting for 7 days → "Still waiting on <reason>? A nudge, or a different step?"
4. A WIP leaf older than the 85th percentile cycle time (needs n ≥ 5) → "This one has been open a while. Split it, or move it to Later?"
5. All steps finished → finish the parent (already built in phase 4; adviser reuses it).
No notifications, no automatic moves.

**Backup and exports** (⋮ → Backup & export), through the Storage Access Framework (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`; no extra permission, no library):
- *Backup (JSON)*: every table, plus schema version, app version and export time. Lossless.
- *Restore*: confirms first ("This replaces the board on this phone"), writes an automatic backup of the current data to the app's files first, validates the file (schema version ≤ current, all ids consistent), then replaces everything in one transaction.
- *Markdown*: the board (columns, cards in order, first steps, notes, families with progress) and this week's statistics first row.
- *CSV* (one file each, chosen in the dialog): sessions, intervals, card events. UTF-8, header row, ISO-8601 local times with offset.

**Fixtures** (sentence-named tests on `Stats`, one hand-made history with known answers):
a reopened card counts once, at its last finish; a card reopened and left open does not count; a parent is never an action and its children are; an archived finished card still counts as finished; a card finished without being started counts as finished but has no cycle time; a stopped-early session counts its minutes; an interval across midnight splits between the two days; a waiting stretch is clipped to the period; an uncertain session does not count until kept; a correction adds its difference at the session's end; a family's progress counts only leaves; median and 85th percentile on a known list; the 25-hour day when clocks go back is one day; a session in Week but not Today counts only in Week.

**Also in phase 5 (alpha5 review):** a parent card in Doing shows its first unfinished step (in step order) as the action: "Next step: Write draft" with Start acting on that step (the step moves into Doing above the parent when started). The parent itself has no Start while it has open steps.

## 8. Phases and model routing

Orchestrator: the main session (Opus 5.5) — design, review of each diff and CI, releases. Implementation: one sub-session at a time on Sonnet 5.5, briefed per phase; Opus sub-agent for a second look at timer recovery and metric fixtures.

| phase | what | who | release |
|---|---|---|---|
| 1 | research, plan, key, scaffold, CI | Opus (main) | 0.2.0-alpha1 |
| 2 | card sheet, moves, gestures, drag, Undo, priority, column edit | Sonnet session; Opus review | alpha2 |
| 3 | focus timer, sessions, recovery, notification, corrections | Opus design, Sonnet session, Opus agent review | alpha3 |
| 4 | Blocked prompt, split editor, families, parent progress, copy prompt | Sonnet session; Opus review | alpha4 |
| 5 | statistics table, adviser, backup/restore, Markdown/CSV | Opus metric fixtures, Sonnet session | alpha5 |
| 6 | declutter, accessibility, upgrade test, final | Sonnet session; Opus final review | 0.2.0 |

## 9. Status and known limitations

- alpha1: board with four columns, add card, priority styling, pinch density. Nothing tested on a real phone.
- alpha2 (phase 2): card sheet (edit, previous/next column, up/down, Move to…, archive, disabled Start focus), horizontal swipe, grip rank drag, long-press drag across columns with placeholder and edge scroll, 4 s Undo, column editor (rename, role, WIP limit, order, add), advisory WIP count. Writes are single transactions with a `card_events` row; Undo restores a snapshot of the board (one level, cleared by adding a card). Column edits write no `card_events` row (that table is per card). Gesture core `gesture.js` has 45 node checks, Java core 38 checks. Not tested on a real phone: thresholds (30 %, 56 px, 400 ms, 10 px slop, 1.5 ratio) are guesses; whether the WebView lets a horizontal swipe on a card win against column scroll-snap (cards use `touch-action: pan-y`); text selection on long-press (suppressed with `user-select:none`).
- Review of alpha2 (Opus): writes are single transactions, Undo restores an exact snapshot, role rules tested. Known limits: Undo lives in memory (lost if Android kills the app within its 4 s); changing a column's role does not backfill started/done of cards already in it; a card moved back to a backlog column keeps its started time (phase 5 counts WIP from the card's current column role, not from `started`); on cards horizontal movement belongs to the card swipe, so the board pans only from headers and gutters — try on the phone.
- alpha3 (phase 3): `Timer.java` (pure rules, 48 core checks) and schema v2 (`work_sessions` + 4 columns, `work_intervals`; upgrade 1 to 2 by ALTER/CREATE only), session writes in `Db` (one transaction each, no Undo snapshot), `TimerAlarm` receiver (inexact alarm, channel "Focus timer", `POST_NOTIFICATIONS` asked at the first start on API 33+), header chip, sheet controls, move confirmation on every path, sessions list with corrections, break in prefs. CI upgrades from the alpha2 release and checks the card survives. Choices where the spec was open: an uncertain session keeps the measured seconds in `active_s` and its interval (the user's Keep / correction is logged in `session_corrections`; phase 5 must not count `uncertain` sessions as work until resolved); a stop of a paused session ends at its last pause; the stopwatch 3 h rule also applies on Stop. Not tested on a real phone: alarm with the screen off, permission dialog, reboot mid-focus, overnight focus.
- Review of alpha3 (Opus): fixed a reboot case — on phones whose boot count reads 0, a focus across a reboot after which the phone ran longer than before it was measured on the restarted monotonic clock; now the boot moment seen by the wall clock decides (3 new checks, 89 core). Phase 5 must not count `uncertain` sessions as work until the user keeps or corrects them. Emulator image changed to `default` (Play services kept killing the app on `google_apis`). Not verified: alarm in Doze, the notification itself, the Android 13 permission dialog, a real reboot mid-focus.
- alpha4 (calm Doing design, section 5b): schema v3 (`cards.next_step`; the four old default column names renamed only where still exact, `Calm.renamed`), the Doing screen as home, first-step question, slim card panel (Start, Finish, More), Someday fold (`Calm.someday`, 30 days, view only), "N min focused" wording, a 10 minute countdown, today numbers from `work_intervals` (uncertain sessions not counted) and cards finished since local midnight (`Calm.dayStart`). 107 core checks. Choices where the spec was open: "Add something" on an empty Doing adds to Doing; the Someday fold changes only the view, so Up/Down in the card panel move by database order. Not tested on a real phone: how the screen feels in use, Someday on real old data.
- alpha5 (phase 4: blocked work and splitting): the Waiting note (`#wnote`, one quiet note, never a dialog) after every move into a column with role blocked (not for a move inside Waiting); "What is it?" is saved as `card_events.info` of that move and shown as "Waiting: ..." (`Db.setImpediment`). Split editor (`Db.splitCard`): non-empty rows become child cards at the top of Later in row order, in the card's family or a new family named after the top card; the card stays where it is. Copy prompt (`MainActivity.copyText`, clipboard only) holds the title, first step and note. Families: 8 fixed colours in creation order (`Family.nextColour`: least used, lowest index) = Blue #1F6FB5/#6EB0F0, Vermilion #C2410C/#FF9A6B, Green #1B7F4B/#5FCB8E, Purple #7B4FA8/#B79BEB, Ochre #946200/#E5BF4A, Magenta #B0306F/#F08DB5, Teal #0E7C86/#4FD0D6, Slate #5B6472/#B4BDC9 (light/dark; contrast on the card at least 4.9:1 light, 5.2:1 dark; closest pair CIE Lab distance 24.9); stripe + initial badge, tap the badge to list the family. Progress "2/5" from leaves (`Family.progress`), "All steps finished" note (`Family.parentToFinish`), archive with or without the steps (detached steps keep the family), parents not counted in "Finished today". The cycle rule (`Family.wouldCycle`) is tested but no screen lets a card change its parent, so nothing calls it yet. Alpha4 review fixes: Today line hidden at zero, header chip hidden while the running card is on the Doing screen. Schema stays 3. 150 core checks. Choices where the spec was open: a split is not undoable (like adding a card, it clears Undo); the Waiting note fades after 20 s; there is no screen to add a reason after Not now. Not tested on a real phone: the note and editor in use, the clipboard, colours on a real screen.
- Review of alpha5 (Opus): the first emulator attempt failed while downloading the emulator ("Premature EOF", adb could not connect) — CI network, not the app; the retry passed. Split screen and family stripe checked in screenshots. Flaw found: after a split the parent stays in Doing with its own Start while its steps sit in Later; fixed in phase 5 (§7).
- alpha6 (phase 5): `Stats.java` (every definition of section 7 on plain rows: periods, card history rebuilt from events, finished/cycle/lead/age/waiting/focus/flow proxy/sessions/daily bars/family table), `Adviser.java` (rules 1 to 5, one note, dismissal state kept in `prefs` as `adv:<rule>:<card>`), `Backup.java` (own small JSON writer/reader, the file check), `Export.java` (Markdown, CSV, ISO times with offset); all Android-free, 232 new core checks on one hand-made history (382 core, 45 JS). Db reads the rows (`Db.input`), writes the backup and replaces all tables in one transaction with a foreign-key check before commit; Bridge: `stats`, `adviser`, `adviserDismiss`, `exportFile`, `restoreFile`, `confirmRestore`, `takeFileResult` (the page polls once a second); the file dialogs are `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT` in `onActivityResult`. The menu now opens Statistics, Backup & export, Edit columns. A parent with open steps shows "Next step" (`Family.firstOpenLeaf`, steps in card-id order = the order they were made) and its Start starts that step and moves it above the parent in Doing. Schema stays 3. Choices where section 7 was open: a median of an even count is the mean of the two middle values (rounded down); the 85th percentile is nearest rank; with fewer than 3 values only n is shown; "Waiting time" and the family table count leaves only; "Finished / all" in the family table is the family's progress now (all time) while the other columns are for the period; the Week/Month bars and a period total never go below zero (a correction larger than what its day holds is cut at 0); an event after "now" is ignored; the adviser order is 5, 3, 2, 4, 1; rule 5 is also shown as a note under the Doing cards (hidden while the move note is on the screen); a leaf means a card with no child at all (archived ones included), so a card whose steps were all archived one by one is not an action. The automatic copy before a restore is `before-restore-<time>.json` in the app's files (the last 3 are kept). Not tested on a real phone: the file dialogs, restore into the real database, the screens on a real device.
- beta1 (phase 6, the finishing step): the text zoom is the pinch density times the phone's font scale (`Pinch.effective`, 70 to 250 %, recomputed in `onConfigurationChanged`, `fontScale` added to `configChanges`); the page learns the density when the fingers are up (`setDensity`, pure rules in `Gesture.Dens`): 90 % or less shows only the family stripe and title on board cards, 130 % or more adds a line (first line of the note, else the card's focus total, `Db.boardJson` now sends `focusS`). Accessibility: board and Doing cards read "#1, title, in Doing, 2 of 5 steps finished, family X"; the drag grip is hidden from screen readers (the card's buttons do the same); sheets and questions take focus, trap it (the page behind is `inert`, Tab wraps, Escape closes), and give it back to what opened them; the Undo bar stays in the page (moved off screen when idle) so its text is announced; notes and timer changes also go to one polite live region `#live`; focus ring; `prefers-reduced-motion` turns transitions off. Statistics: "Typical time to finish", "after 3 finished" instead of n, "Typical time" in the table, n only in "More numbers", shorter info line. CSV: `Export.safe` puts an apostrophe before a text cell that starts with = + - @ (tab, carriage return); numbers untouched. How it works (menu, 98 words). `Family.wouldCycle` (never called) and its tests were removed; the page and Java have no other function or CSS rule that nothing uses (checked by a script). Smoke: font size 1.5, How it works, night mode (`cmd uimode night yes`) with `tests/dark.py` checks of the background and the family stripe, back to day mode, and a check that the WebView console shows no error; upgrade from alpha6. 394 core checks, 57 JS checks.

### v0.2.0 status (after beta1)

**What works** (rules tested on a PC; the screens in an Android 14 emulator in CI): Doing as home with Start, first-step question and the focus timer (10 / 25 / 50 minutes, stopwatch, pause, stop, break, recovery of a session the phone interrupted); the full board with swipe, rank grip, long-press drag and buttons for all of it; Undo (4 s); Waiting note and the reason on the card; Someday fold; split into steps with families (colour, letter, "2/5", next step); statistics with period choice; one quiet adviser; backup, restore, Markdown and CSV; density by pinch and by the phone's font size; dark theme; screen-reader labels and focus handling; reduced motion; How it works; upgrade from the previous release keeps the data.

**Known limits.** Undo is one level and lives in memory (lost if Android kills the app within 4 s; adding a card or splitting clears it). A column counts as Doing, Waiting or Finished by its role now (earlier roles are not stored). Changing a role does not backfill cards. The Doing limit is advice only. Column edits write no `card_events`. The card list of a family and the density rules apply to the board; the Doing screen does not change with density. A board card carries its family badge button inside a button-role card (nested; a screen reader reaches the family list from the Doing screen and the card sheet is the main path). Only the first board and only English exist. The swipe, drag and hold thresholds (30 %, 56 px, 400 ms, 10 px slop, 1.5 ratio) are guesses. The font-size multiplication is capped at 250 %; at a very large font the header (52 px high) and the three-button rows may be tight.

**Never verified on a real phone.** The Android file dialogs and restoring into the real database; the alarm and the notification with the screen off, in Doze or after a reboot; the Android 13 notification permission dialog; swipe and drag against column scrolling; text selection on long-press; two-finger pinch (the emulator cannot pinch: the density rules are tested as pure functions and in a browser with a stub, the pinch handler itself is not run); TalkBack (the focus and live-region code was run in a desktop browser only, never with a screen reader); the real font scale and dark theme on a physical screen (checked with the emulator's font scale 1.5 and night mode); a large board; battery and speed over days.
