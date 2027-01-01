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
Decision: no foreground service, no exact-alarm permission (see §5). *Changed on 2026-12-25: the alarm is exact now, see 18.3.*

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

**Alarm:** `AlarmManager.setAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP, run_elapsed + remaining)` (no exact-alarm permission; exact since 0.7.0-beta2, see 18.3). Re-armed on resume and app start. The receiver (exported=false) calls recover and posts "Focus done: <card> · 25 min". Lost at reboot; the next app start recovers. No foreground service, no boot receiver.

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

## 10. v0.3 plan: friendlier swipe, faster capture, calendar, weekly review (Opus, 2026-12-06)

Brief: Jacek tried 0.2.0-beta1 on his phone: "swiping works but is a bit unfriendly". He asked for three things: (1) better swipe, (2) quick capture, a distraction note and "Plan it" in the calendar, (3) a weekly review and free time from the calendar. Plan only; Sonnet builds, Opus designs and reviews. Answers from the Q&A of 2026-12-06 are marked **(Jacek)**.

**Status of phase A (alpha1, 0.3.0-alpha1):** built. `gesture.js` has `CFG` ratio 1.2, `long` 0.6, `fling` 0.6 px/ms over `flingWin` 80 ms with `flingMin` 40 px, `Gesture.DOING` (hold Infinity, grip 0), `Gesture.swipeTarget(role, dir, long, columns, idx)` and the state fields `ok`, `armed`, `long`, `dir`; the page asks for destinations through `info.offer`. 109 node checks (was 57). `index.html`: the same handlers serve the board and the Doing screen (`bindSwipe`), the label sits in the gap behind the card, `A.haptic()` ticks once per upward crossing, fly-out 120 ms (none under reduced motion), the move goes through `guardMove` and `mv` like the buttons. `tests/swipe_feel.js` passes 29 of 29 cases on the new page (21 of 29 failed on 0.2, table in 10.4); it skips itself when Playwright is missing, so `tests/run.sh` still runs in CI. Choices where this section was open: `swipeTarget` gives a long swipe only to a Doing card (for every other role long = short; with no Waiting column a long swipe on a Doing card still goes to Later); a custom column needs the card's own column index (`idx`) to find its neighbour; the swipe and the Finish button differ in one place: the card sheet's Finish button is not disabled for a parent with open steps in the 0.2 code (only Start is hidden), but the swipe offers no Finish there, as 10.2 and case (h) say. Headless Chromium sends a touch event only about every 30 ms when each one is awaited, so the harness sends moves without waiting; the 80 ms flick (a) is close to the fling limit and may rarely fail on a loaded machine. Not tested on a phone: the feel of every threshold, the haptic tick, a real thumb against column scroll.

**Status of phase B (alpha2, 0.3.0-alpha2):** built. New core classes `Capture.java` (title and note from a shared subject and text; a title cut at 200 characters keeps the cut part in the note; a text equal to the title is not repeated) and `Free.java` (`merge`, `state`, `suggestMinutes`, `suggestStart`), 50 new core checks in `tests/T6.java` (444 in all). `ShareActivity` (exported, translucent, `ACTION_SEND` text/plain) adds the card through `Db.addToLater` (new; one transaction through the existing `addCard`, now with a note argument; a `card_events` create row as always). The shortcut `res/xml/shortcuts.xml` (labels in `res/values/strings.xml`, which `aapt2 compile --dir app/res` picks up) sends `pl.littlekanban.ADD` to `MainActivity`; it is read in `onCreate` and `onNewIntent` and the page picks it up with `takeAdd()`. The one-field sheets (Add to Later, Note a thought) use the existing `dlg` sheet, so focus, trap, inert, give-back and Close are the same as everywhere. The Doing screen redraws when the app comes forward (`refreshNow`), so a shared card is there at once. Calendar: `READ_CALENDAR`, asked when the menu switch is turned on (refused: back to off, the page hears `calendarChanged`); the reader queries `CalendarContract.Instances` with begin, end, all-day, availability and own attendee status only (no title column), drops all-day, free and declined, and a `SecurityException` gives "nothing"; the answer is cached 60 s. Differences from the text above: `suggestStart` takes the end of the day as well as tomorrow 09:00, because only the caller knows where the day ends; and `planIt(title, description)` takes the text from the page, which already knows the open step, so the bridge needs no extra database query. Not tested on a phone: the permission dialog, a real calendar (declined, all-day, free, overlapping), a real calendar app opening, the shortcut and the keyboard from it, sharing from real apps.

**Status of phase C (alpha3, 0.3.0-alpha3):** built. New core class `Review.java` (no Android imports, in `tests/core.txt`, checks in `tests/T7.java`, 497 core checks in all): `due(now, tz, reviewDay, last, notNowDay)` (the review day and the day after, only when the last review is more than 5 days old or never, not after "Not now" today, never when off; day boundaries by `Calm.dayStart`, the weekday read in the phone's zone, so a 23 hour day at a clock change is no special case: tested in New York and Tokyo), `week(input)` (finished leaves since Monday, latest first, and the week's focus seconds; it uses `Stats.bounds`, `Stats.replay`, `Stats.compute` and a new one-line accessor `Stats.finishedIn`, which `compute` now uses too, so the list and the number cannot differ) and `data(input)` (Waiting with reason and days, Doing, Later with Someday last, Someday by `Calm.someday`). The settings are keys of the `prefs` table (so they are in the backup): `review_day` ("0" to "6", "off"; default 0 = Sunday), `review_last` (wall ms), `review_notnow` (the local midnight of the day "Not now" was pressed, which is the "local date" of the plan). Bridge: `reviewDue`, `reviewData`, `reviewNotNow`, `reviewDone`, `reviewDay`, `setReviewDay`. Page: the quiet line sits at the foot of the Doing screen, above the Later / Waiting links (it should not push the cards down); menu entry "Weekly review"; one sheet `#rsheet` with the count "2 of 4", Back, Next and Close at the top (so the Undo bar at the bottom never hides them), the page heading takes focus on each page, a row that is acted on hands focus to the next row. Choices where the text was open: "Keep" and "Keep waiting" only mark the row "Staying in ..." for this review (nothing is written); picked cards are moved when the user leaves page 3 (Next, Back, Close or Finish), last picked first, each with `moveCard(..., 0)`, and the bar says "N cards at the top of Later" without Undo because only the last move could be undone; "Let go of all N" archives each card without its steps (`withSteps` false, so steps that are not Someday stay), also without Undo; a card with steps asks the same question as the Archive button; "Back to Doing" and "Later" put the card at the top of the column and show the normal bar with Undo, after which the page refreshes. Also fixed from the phase B review: the calendar query only reads calendars that are switched on (`Instances.VISIBLE = 1`). `Db.VERSION` stays 3. Not tested on a phone: how the quiet line and the pages look and feel under a thumb, TalkBack, whether the review day logic is right across a real weekend.

### v0.3.0 status (after beta1)

**What works** (rules tested on a PC, the screens in an Android emulator in CI, the page in a desktop browser at 390 px wide in light and dark): swipe by meaning with flick, long swipe to Waiting, label and tick, and the same swipe on the Doing screen; share to Later, the Add to Later shortcut, Note a thought during a focus; Plan in calendar; optional free time from the calendar (event times only, off by default); the weekly review with its four pages, the quiet line and the review day. Tests: 497 core checks, 109 gesture checks, 29 swipe feel cases (`tests/swipe_feel.js`, cloud session only). The upgrade test installs v0.2.0-beta1 and updates it to this build.

**Finishing pass (phase D).** A browser check of every new screen found no console errors, no unnamed controls and no touch target under 48 px. It did find a few text colours just under 4.5:1 contrast (muted text in both themes, the blue Finish label and the red Archive in dark); the three colours were adjusted. The review's Back / Next row now wraps instead of pushing Next off screen at very large text.

**Known limits.** The Finish button in the card panel of a parent with open steps is still enabled, while the swipe gives no Finish there (a parent is finished through its steps). Left as it is: disabling it would remove the only way to finish a parent whose steps are abandoned. Undo is still one level and in memory. The calendar read needs the user's permission and works only with calendars synced to the phone's calendar provider. The Wait label uses a pause symbol that depends on the phone's fonts.

**Never verified on a real phone.** The swipe feel under a real thumb (thresholds, fling speed, the haptic tick), sharing from real apps (browser, Gmail), the shortcut and the keyboard coming up from it, the calendar permission dialog and reading a real calendar (declined, all-day, overlapping events), Plan in calendar with a real calendar app, the weekly review under a thumb, TalkBack, and everything listed under 0.2.0 that was not verified either.

### 10.1 Why the swipe feels unfriendly (read from the 0.2 code)

1. **Wrong destination.** A swipe moves one column (`gesture.js` `target()`). The columns are Later · Doing · Waiting · Finished, so a swipe right on a Doing card sends it to **Waiting**, not Finished. Finishing is the most common action.
2. **A quick flick does nothing.** A swipe counts only by distance: 30 % of the card's width (`CFG.commit`), about 90 px. Speed is ignored, so a short, fast thumb flick springs back.
3. **Thumb arcs turn into scrolling.** The direction is decided after 10 px and needs |dx| > 1.5·|dy|. A thumb moves in an arc, so a sideways swipe that starts slightly upwards becomes a scroll.
4. **No preview.** Before you let go you only see a red or blue tint. It doesn't say where the card will go, and red means "wrong" (the calm design avoids red).
5. **The card disappears.** After a move the board redraws at once; nothing shows where the card went.
6. **The home screen has no swipe.** Doing is where you spend most of your time; it only has buttons.

### 10.2 Decisions

**Swipe by meaning, plus one long swipe (Jacek).** The destination depends on the role of the card's column, never its name or position. "Column for role R" = the first column with role R in board order. If there is no such column, that direction does nothing (the card springs back and the label shows nothing).

| card is in (role) | swipe right | swipe left | long swipe left (≥ 60 % of width) |
|---|---|---|---|
| backlog (Later) | active (Doing) | nothing | nothing |
| active (Doing) | done (Finish) | backlog (Later) | blocked (Wait) |
| blocked (Waiting) | active (Doing) | backlog (Later) | nothing |
| done (Finished) | nothing | active (reopen in Doing) | nothing |
| custom | next column in order (0.2 behaviour) | previous column | nothing |

- A swipe does exactly what the matching card-panel button does, through the same function: `sFinish` for done, the More… Later and Wait actions, `mv` for the others. This keeps all side effects identical: `guardMove` ("Stop and log 12 min?"), the Waiting note after entering a blocked column, the "all steps finished, finish the parent?" prompt, and Undo. Rule: **a swipe is only offered where the button is offered.** For example, a parent with open steps has no Finish button, so swiping right on it does nothing.
- There is one long swipe only (left from Doing = Wait). No other long swipes and no settings for swipe actions.

**Feel (numbers are starting points; all in `Gesture.CFG`, tuned on the phone):**
- Direction: `slop` 10 px stays; `ratio` goes from 1.5 to **1.2**. Once the gesture is `swipe-h`, vertical movement is ignored until the finger lifts.
- Commit: |dx| ≥ 30 % of the width, **or a fling**: speed ≥ 0.6 px/ms over the samples of the last 80 ms, |dx| ≥ 40 px, and the speed in the same direction as dx. A fling never triggers the long swipe; long needs real distance (≥ `long` = 0.6 of the width).
- Moving back below a threshold disarms it (you can always change your mind before lifting).

**Preview and feedback:**
- A label sits behind the card on the side the card uncovers: "Finish ✓", "Later", "Wait ⏸", "Doing", "Reopen". It fades in with distance (opacity = |dx| / threshold) and turns bold when armed. At ≥ 60 % on a Doing card, the left label changes from "Later" to "Wait ⏸".
- Colours: forward uses `--blue`; aside and wait use `--muted` on a neutral background. **No red** (remove `.sw-l` red).
- **Haptic tick** once each time a threshold is crossed upwards (armed, and long armed). This goes through a new bridge method `haptic()` → `runOnUiThread(webView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK))`. No permission is needed, and it follows the phone's own vibration setting.
- **Fly-out:** on commit the card slides off (translateX ±width, opacity 0, 120 ms), then the move runs and the page redraws. The bar says what happened and offers Undo ("Finished · Undo"). With `prefers-reduced-motion`, there is no slide and no fade.
- No-target direction: the card follows the finger at 15 % (rubber band, as now) and shows no label.

**Doing screen gets the same swipe (Jacek)** on its `.dcard` cards, with the same table. There is no rank grip and no long-press drag on Doing (`cfg.hold = Infinity`, `grip = 0`). A tap must still reach the buttons inside the card (Start, the card title): on Doing, the touch handler calls `preventDefault` only on `touchmove` once the state is `swipe-h`, never on a tap. The help text ("How it works") is updated for the new swipe meanings.

**Quick capture.**
- *Share to Little Kanban:* a new small `ShareActivity` (exported, translucent, no UI) handles `ACTION_SEND` with `text/plain`. Title = first non-empty line of EXTRA_SUBJECT, else of EXTRA_TEXT, cut to 200 characters. Note = the rest (links, extra lines). The card goes to the **top of Later** through the normal add path (one transaction, `card_events` create row). Then a Toast "Added to Later" and `finish()`, so the person stays in the app they shared from. The pure split goes in a new core class `Capture.java` (no Android imports, added to `tests/core.txt`). The `MainActivity` reloads in `onResume` as now.
- *App icon shortcut:* a static shortcut "Add to Later" (`res/xml/shortcuts.xml`, `<meta-data android:name="android.app.shortcuts">`). It opens `MainActivity` with action `pl.littlekanban.ADD`, which opens a one-field sheet "Add to Later" with the keyboard up. Check that `aapt2 compile` picks up `res/xml` in `build.sh`.

**Distraction note during a focus.** While a focus runs, the running Doing card shows a 48 px button "Note a thought". It opens one field; Enter or Save adds a card at the top of Later with the note "Noted during a focus on <card title>". The timer is untouched. The live region `#live` says "Saved to Later". Nothing is counted (no interruption score).

**Plan it (calendar, no permission).** The card panel's More… gets "Plan in calendar". Bridge `planIt(cardId)` sends `Intent.ACTION_INSERT` on `CalendarContract.Events.CONTENT_URI`:
- TITLE = card title (for a parent with an open step: "<step> (<parent>)");
- DESCRIPTION = first step and note, plus "From Little Kanban";
- begin = the time from `Free.suggestStart` (below), end = begin + 25 min.

The person sets the real time in their calendar app and saves there. If there is no calendar app (`ActivityNotFoundException`), the bar says "No calendar app found". Nothing is stored in our database.

**Free time from the calendar (Jacek: early, together with Plan it).**
- An opt-in switch in the menu: "Show free time from my calendar". Turning it on asks for `READ_CALENDAR` (new `<uses-permission>`; still **no INTERNET permission**). If it's refused, the switch goes back to off.
- `Db` is not involved. A small reader queries `CalendarContract.Instances` for [now, local midnight] and leaves out all-day events, events marked free (`AVAILABILITY_FREE`) and events the person declined (`SELF_ATTENDEE_STATUS = DECLINED`). It passes plain (begin, end) pairs to the new core class `Free.java`. Event titles are **not** read, shown, stored or exported: only times.
- `Free.java` (pure, core tests):
  - `state(intervals, now, dayEnd)` → busy now until T / free until T (minutes) / free for the rest of the day / nothing (no data).
  - `suggestMinutes(freeMin)` → the largest of 50 / 25 / 10 that fits in freeMin − 5 min, else 10.
  - `suggestStart(intervals, now)` → the next quarter hour, moved to the first gap of ≥ 25 min today, else tomorrow 09:00.
  - Overlapping and nested events merge; an event that started earlier but is still running counts as busy.
- The Doing screen shows one quiet line under the today line: "Free until 14:00 · 50 min", "In a calendar event until 14:30" or "Free for the rest of today". The Start choice highlights `suggestMinutes`; nothing is ever blocked. The calendar is read when Doing renders, cached for 60 s.

**Weekly review (Jacek: menu entry plus a quiet line).**
- Prefs: `review_day` (0 to 6, default 0 = Sunday; "off" possible; chosen in the review's last page and in the menu), `review_last` (wall ms), `review_notnow` (local date).
- **Quiet line** on Doing: "Weekly review · 10 min" with "Not now". It shows on the review day and the day after, when `review_last` is more than 5 days old and "Not now" was not pressed today. Pure rule in `Review.due(now, zoneDayStart, day, last, notNow)`; core tests cover the day after, the 5-day rule, Not now, the day boundary and "off". No notification.
- **Four pages** in one sheet (Back / Next, "2 of 4", Close at the top; focus rules as for every sheet):
  1. *Finished this week* (Monday 00:00 to now, `Stats` week definitions): "You finished 6 things and focused 4 h 10 min", then the titles. No comparison with other weeks.
  2. *Waiting*: each card in a blocked column with its reason and days waiting. Buttons: Back to Doing · Later · Keep waiting.
  3. *Doing and next up*: each Doing card with Keep / Later; then "Pick up to 3 for next week" from Later (Someday cards last, as checkboxes). The picked cards move to the top of Later in the order picked, which is what the empty Doing screen offers first.
  4. *Someday*: cards untouched for 30 days. "Let go" archives one card; "Let go of all N" archives all of them after a confirm. The screen says "Archived cards stay in backups and exports". Also on this page: the review day choice.
- Every move or archive goes through the existing functions (one transaction, `card_events` rows). Undo covers only the last action, as everywhere; the screen doesn't promise more. "Finish review" sets `review_last` and shows "Review done" in the bar.

**No schema change in v0.3** (`Db.VERSION` stays 3). The only new stored data are prefs keys. The upgrade test still runs, but from v0.2.0-beta1 (the workflow currently downloads v0.2.0-alpha6: update it).

### 10.3 Decided against, for now (and why)

- **Two-way Google Calendar sync (Google API):** needs the internet permission, a Google account and sign-in, all three against the app's rules. It also copies what the Calendar app already does.
- **A calendar grid or month view inside the app:** heavy, and the calendar app does it better. "Plan it" plus "Free until" give the useful part.
- **Writing focus sessions into the calendar:** a second permission (write) and calendar clutter. Statistics already show focus time.
- **Due dates and "overdue":** dated things go into the calendar with "Plan it". "Overdue" and red clash with the calm design. Revisit only if Jacek misses dates after using Plan it.
- **Recurring cards:** a scheduler and settings for little gain. A repeating calendar event, or a card kept in Later, does it.
- **Tags, labels, filters, search:** families already group. More fields mean more upkeep, which is the trap the app avoids.
- **Home-screen widget:** the largest effort (RemoteViews, update timing). Do it after v0.3 only if share plus the shortcut aren't fast enough.
- **Quick Settings tile, voice capture:** the share target and shortcut cover capture; the keyboard's microphone already does voice.
- **Customisable swipe actions, more long swipes:** hidden rules nobody remembers. One long swipe is the limit.
- **Red swipe tint:** red means "wrong" or "delete".
- **Interruption counts, scores, streaks, automatic next focus or break:** against the "no scores, never automatic" rules (sections 3 and 5b).
- **A weekly review notification:** Jacek chose the quiet line instead.

### 10.4 Testing ("I count on you to test")

1. **Swipe measurement first (before any change):** a Playwright script in `tests/swipe_feel.js`. It runs in the cloud session, not CI (the runner has no Playwright, and the APK stays library-free). It loads `index.html` with a stub `Android` bridge (a fixed board: two Later, two Doing, one Waiting, one Finished) at 412×915 and sends real touch sequences through CDP `Input.dispatchTouchEvent` with timestamps. It prints a table of what happened for each case:
   - (a) fast flick right of 60 px in 80 ms on a Doing card;
   - (b) slow drag right of 60 px over 600 ms;
   - (c) thumb arc: 140 px right while rising 70 px (about 27°);
   - (d) vertical scroll of 200 px with 15 px sideways drift;
   - (e) a long swipe left at 65 %, and the same released at 45 %;
   - (f) a swipe left on a Later card (nothing);
   - (g) a tap on the Doing card's Start button (choices open, no swipe);
   - (h) a right swipe on a Doing parent with open steps (nothing).
   The 0.2 baseline is recorded in this section; the new build must show: a, c, e moved as the table says; b, d, f, h unchanged; g opens Start. The harness also checks the label text at each threshold and that `haptic()` was called exactly once per arming.
2. **Node, in CI (`tests/gesture.js`):** new sentence checks for the pure parts.
   - `Gesture.swipeTarget(role, dir, long, columns)` for every row of the table, with a missing role and with custom columns.
   - Fling: commits a short fast swipe; doesn't commit a short slow one; doesn't commit when the speed points against dx; never chooses long.
   - Moving back below a threshold disarms it.
   - The 1.2 ratio decides a 27° arc as swipe and a 15 px drift on a 200 px scroll as scroll.
   - Doing config: no drag, no grip.
3. **Java core (`tests/run.sh`):** `Capture`, `Free`, `Review` with sentence names (for example "a declined event does not make the person busy", "overlapping events merge into one busy stretch", "the review is due the day after the review day if not done").
4. **Emulator smoke (CI):**
   - `adb shell input swipe` with a 120 ms duration right on the Doing card → it appears under Finished; Undo brings it back.
   - A share intent: `am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "Buy stamps" -n pl.littlekanban/.ShareActivity` → "Buy stamps" is in Later.
   - The review sheet's four pages open (screenshots).
   - "Plan it" needs a calendar app; the emulator image may have none, so only check that the bar says something sensible.
5. **Only on the phone (Jacek), written in the release notes:** does the swipe feel right (thresholds)? Is the haptic tick noticeable but not annoying? Does share work from the browser and from Gmail? Does "Plan it" open Google Calendar filled in? Is "Free until" correct with a real calendar (declined, all-day and overlapping events)?

**0.2 baseline** (run on the 0.2.0-beta1 page, before any change in phase A; `ASSETS=<copy of app/assets> node tests/swipe_feel.js`; the "expected" column is the NEW behaviour, so the failures are the point):

```
case                                                                        expected                                what happened            result
[board] (a) fast flick right 60 px in 80 ms, Doing card                     moves to Finished (21>4)                none                     FAIL
[board] (b) slow drag right 60 px over 600 ms                               no move                                 none                     ok
[board] (c) thumb arc 140 px right, rising 70 px                            moves to Finished (21>4)                none                     FAIL
[board] (d) vertical scroll 200 px, 15 px drift                             no move                                 none                     ok
[board] (e) long swipe left, released at 65 %                               moves to Waiting (21>3)                 21>1                     FAIL
[board] (e) label at 45 % and at 65 %                                       "Later" op 1, then "Wait ⏸" bold        no label / no label      FAIL
[board] (e) haptic ticks on the way to 65 %                                 2 (armed, then long)                    0                        FAIL
[board] (e) same swipe left released at 45 %                                moves to Later (21>1), 1 tick           21>1, 0 tick(s)          FAIL
[board] (k) label going right at 15 % and 40 %                              faint "Finish ✓", then bold "Finish ✓"  no label / no label      FAIL
[board] (k) ticks: armed, back, armed again, back; then release at 10 %     2 ticks, no move                        0 tick(s), none          FAIL
[board] (h) right swipe on a parent with open steps                         no move, no label                       22>3, no label           FAIL
[doing] (a) fast flick right 60 px in 80 ms, Doing card                     moves to Finished (21>4)                none                     FAIL
[doing] (b) slow drag right 60 px over 600 ms                               no move                                 none                     ok
[doing] (c) thumb arc 140 px right, rising 70 px                            moves to Finished (21>4)                none                     FAIL
[doing] (d) vertical scroll 200 px, 15 px drift                             no move                                 none                     ok
[doing] (e) long swipe left, released at 65 %                               moves to Waiting (21>3)                 none                     FAIL
[doing] (e) label at 45 % and at 65 %                                       "Later" op 1, then "Wait ⏸" bold        no label / no label      FAIL
[doing] (e) haptic ticks on the way to 65 %                                 2 (armed, then long)                    0                        FAIL
[doing] (e) same swipe left released at 45 %                                moves to Later (21>1), 1 tick           none, 0 tick(s)          FAIL
[doing] (k) label going right at 15 % and 40 %                              faint "Finish ✓", then bold "Finish ✓"  no label / no label      FAIL
[doing] (k) ticks: armed, back, armed again, back; then release at 10 %     2 ticks, no move                        0 tick(s), none          FAIL
[doing] (h) right swipe on a parent with open steps                         no move, no label                       none, no label           ok
[board] (f) swipe left on a Later card                                      no move, no label                       none, no label           ok
[board] Later card swiped right 45 %                                        moves to Doing (11>2)                   11>2                     ok
[board] Finished card swiped left 45 %                                      reopens in Doing (41>2)                 41>3                     FAIL
[board] Waiting card swiped right 45 %                                      moves to Doing (31>2)                   31>4                     FAIL
[doing] (g) tap on the Start button of a Doing card                         time choices open, no move              choices open, none       ok
[doing] (i) reduced motion: move within 40 ms of the lift                   moved already (21>4)                    none                     FAIL
[doing] (i2) normal motion: not moved at the lift, moved after the fly-out  none, then 21>4, bar "Finished"         none, then none, bar ""  FAIL
29 cases, 21 not as expected
```

### 10.5 Phases and model routing

Each phase ends as before: green CI for the exact commit and a GitHub pre-release. Sonnet sessions get this section as their brief. Opus reviews every diff.

| phase | what | who | release |
|---|---|---|---|
| A | swipe: measure 0.2 (`swipe_feel.js` baseline), `swipeTarget` table, fling, ratio 1.2, long swipe, label, haptic bridge, fly-out, no red, Doing screen swipe, help text, node checks, smoke swipe | Sonnet builds; **Opus** reviews the gesture diff, reruns `swipe_feel.js` and tunes CFG if a case fails | 0.3.0-alpha1 |
| B | `Capture` + `ShareActivity` + shortcut; distraction note; `Free` + calendar reader + opt-in switch + Doing line + Start highlight; Plan it | Sonnet builds; **Opus** reviews the permission flow, the calendar query (declined, free, all-day) and that no event title is stored | 0.3.0-alpha2 |
| C | `Review.due`, quiet line, four review pages, review day choice | Sonnet | 0.3.0-alpha3 |
| D | versions (versionCode 8+, `MainActivity.VERSION`), README (permissions now: notifications, optional calendar read), release notes with the phone checklist, upgrade test from v0.2.0-beta1, final smoke | Sonnet; **Opus** final review | 0.3.0-beta1 |

Phase A is the most valuable and the most delicate: build it first and alone, and get Jacek's verdict on the feel before B.

## 11. v0.3 beta2: one-tap Start, a log that writes itself, split when stuck, calmer drag (Opus, 2026-12-06)

Brief: Jacek's phone test of 0.3.0-beta1. (1) Starting a focus is too much work: Start should just start; write the note by itself; show the number of sessions. (2) He liked the split suggestion and wants it offered when a card goes to Waiting. (3) Moving a card a little to the left or right pans the board too fast to control; make it two-stage: a small move pans slowly, a bigger one faster. Answers from the Q&A of 2026-12-06 are marked **(Jacek)**.

### Status of phase E (Sonnet, 2026-12-06; not a release, versions are raised in phase F)

Built: one-tap Start with `focus_last` and Other length (Doing card, card panel, parent's next step; the first-step question is gone from Start, the field stays in the panel); presets 10 / 20 / 50 / stopwatch, `Free.suggestMinutes` 50 / 20 / 10; schema v4 with `work_sessions.memo` (one `onUpgrade` block), `Db.setMemo` (one transaction with a `memo` card_events row), bridge `setMemo`, `focusLast`, `setFocusLast`, `memoAsked`, `setMemoAsked`; core class `SessionLog`; the Log list in the card panel (memo and time edited separately); the quiet after-focus note with Save, Break 5 min (countdown reached its target only) and Skip; session counts (`Calm.counts`, `Calm.sessionSums`; `sessN` and `sessS` per card, `sessions` today) on the Doing card, the board card, while running and in the today line; CSV `memo` column, Markdown log lines; tests `T8`, `tests/start_feel.js`, `tests/smoke.sh`, and `tests/upgrade.sh` now upgrading from 0.3.0-beta1 with a session.

Decisions made while building: (1) the time on a card count is the sum of the sessions' stored active seconds (so a correction shows), not of the intervals; (2) a running or paused session counts but adds no time yet; (3) the after-focus note is asked for every ended session, also one under a minute (it then says only "What did you do?"), and for a session that ended in the last 12 hours while the app was closed (since 0.7.0-beta2: only a session of a minute or longer, for an hour, and on the card itself, see 18.2); (4) the note stays while the field has focus or text; (5) the panel's old Break button is gone, its place is the note; the break clock still shows in the panel; (6) `Free.SLOT` (25 minutes, the gap "Plan in calendar" looks for) is not a focus preset and is unchanged.

Not tested on a phone: the note over the soft keyboard, one-tap Start with notification permission on Android 13+, the app-closed path (it is covered only by the emulator upgrade test, which leaves a stopped session for the new build to ask about), and the look of the Log at large text. Nothing of phase F (Waiting split, drag pan) is built.

### Status of phase F (Sonnet, 2026-12-06)

Built: the Waiting note is now "What is it waiting on?" with a field, the hint "Or split off a step you can do now." and Save · Split into steps · Not now (Save needs text; Split into steps saves a typed reason with `setImpediment`, then opens the split editor; no split button, and no hint, for a card with open steps; the note's fade already waits while its field has focus or text). Adviser rule 3 has the same Split into steps button (also not for a card with open steps). After a split the bar says "3 steps in Later". Pure `Gesture.edgeSpeed(dist, armed, dwellMs, cfg)` with the `edge*` keys in `Gesture.CFG` and `Gesture.VERT` (200 / 700) for the card list; `edgeScroll` in index.html uses the rAF time delta (clamped to 50 ms) times that speed, with sub-pixel carry, for the board and the list. Arming: a side is armed when the finger has moved 24 px towards it from the furthest point it has been at since the drag began; the 250 ms dwell counts from when the finger came into the 72 px zone. A tick (`A.haptic`) when the drop place enters another column. Tests: 14 new `edgeSpeed` checks in `tests/gesture.js`; `tests/swipe_feel.js` cases (j), (j2) for the Waiting note and (m) to (m5) for the drag (no pan while holding inside the zone; slow stage starts about 250 ms after the finger comes back in at about 240 px/s; fast stage about 900 px/s; a tick on entering the next column); `tests/smoke.sh` checks Split into steps after a move into Waiting and uses Undo to bring the card back.

Judgement calls: the old "What is it?" dialog, "Split into smaller steps" and "Move elsewhere" buttons are gone from the note (the card panel still has Move to); arming is measured from the furthest point away from the edge, so a finger that starts in the zone arms by leaving and coming back or by moving 24 px further in; the vertical list pans with the same rules at 200 / 700 px/s; the two stages ramp between 32 and 24 px from the edge. Not tested on a phone: the pan and tick under a real thumb and on a 120 Hz screen (only checked for equal px per second at 60 and 120 fps by arithmetic), the note over the soft keyboard.

### beta2 status

0.3.0-beta2 (versionCode 12) is prepared on the branch: phases E and F built, release notes and README written, upgrade test still from v0.3.0-beta1. It is a release only when the manual CI run on main is green for the exact commit and publishes it. Open for Jacek's phone test: PLAN 11.4 item 5, including whether the gutter pans also feel too fast.

### 11.1 What is wrong now (from the code)

- **Start takes 3 to 4 steps:** Start → "What is the first 10-minute step?" (first time per card) → a choice of 10 / 25 / 50 / stopwatch → the timer. This is the moment a hesitant person most needs to be easy; every question is a reason to put it off.
- **Edge pan during a drag** (`edgeScroll`, index.html):
  - **Fixed speed per frame:** 14 px per animation frame as soon as the finger is within 56 px of the screen edge. That's 840 px/s at 60 Hz and **1680 px/s on a 120 Hz phone**, so a column (86 % of the width) flies past in about 0.2 s.
  - **No arming:** a card is nearly as wide as the screen, so a long-press on its right or left part puts the finger in the edge zone at once, and the board starts panning before the person has moved at all.
  - The list's vertical edge scroll has the same two faults (10 px per frame).

### 11.2 Decisions

**One-tap Start, remembering the last length (Jacek).**
- Every Start button starts at once, with no dialog, using the length used last: pref `focus_last` = "20" (minutes) or "sw" (stopwatch), default **20**. The button says it: "Start 20 min" / "Start stopwatch".
- A small link next to it, "Other length" (48 px target), opens 10 · 20 · 50 · Stopwatch. Choosing one starts it and becomes the new `focus_last`.
- Presets become 10 / 20 / 50 / stopwatch (25 goes). `Free.suggestMinutes` uses 50 / 20 / 10.
- With free time from the calendar on, if the free time is shorter than `focus_last`, Start uses `Free.suggestMinutes` instead ("Start 10 min", the free-time line explains why). `focus_last` doesn't change.
- **The "first 10-minute step" question is removed from Start.** The first step stays an optional field in the card panel. A parent's Start still starts its next step.
- Existing installs: no migration; `focus_last` is missing, so 20.

**A log that writes itself, with an optional "What did you do?" afterwards (Jacek: options 2 and 3).**
- **Schema v4** (`Db.VERSION = 4`, one `onUpgrade` block): `ALTER TABLE work_sessions ADD COLUMN memo TEXT`. Nothing else changes; the upgrade test runs from 0.3.0-beta1.
- **The log is drawn from the sessions, never typed by the app into the note.** The card panel shows a "Log" list under the note, newest first, one line per ended session that isn't `uncertain`, for example "6 Dec 14:05 · 20 min · drafted the intro". The line is made from stored times (`started`, the active seconds after corrections) by a pure `SessionLog.line(...)`, so a correction changes the line and nothing is ever invented (CLAUDE.md rule). Without a memo the line just ends at the length.
- **"If no note":** at large density, a board card without a note shows its newest log line where the note's first line would be.
- **Afterwards, not before:** when a focus ends (target reached, or Stop), the quiet note (`#wnote`, never a dialog) asks "20 min done. What did you do?" with one optional field and Save · Break 5 min · Skip. Save writes the memo (`Db.setMemo(sessionId, text)`, one transaction with a `card_events` row of type `memo`). Skip or the 20 s fade leaves the auto line.
  - A focus that ended while the app was closed (alarm or recovery) gets the same note once, the next time Doing shows. `memo_asked` holds the last session id asked about.
  - The memo can be edited later in the Log list (the same place as time corrections; a memo edit is not a time correction and writes no `session_corrections` row).
- Exports: CSV sessions gets a `memo` column (through `Export.safe`). Markdown lists the log under each card. The backup carries the column; restoring an older backup without it works (memo stays NULL).

**Number of sessions (Jacek: on the card, while running, in the today line).** A session counts if it has ended and isn't `uncertain`, or if it is running now. Stopped-early sessions count; words stay calm, no streaks.
- *On the card:* "3 sessions · 1 h 05 min" on the Doing card, and on board cards at normal and large density. A parent shows the sum over its steps and itself.
- *While running:* "Session 3 on this card" under the running time.
- *Today line:* "Today: 4 sessions · 1 h 20 min focused · 2 finished".
- Counts come from Java: `Db.boardJson` adds `sessN` per card; the today numbers add `sessions`. The pure counting rule goes in `Calm` or `Stats`, with core tests.

**Split when a card goes to Waiting (Jacek).**
- The Waiting note becomes: "What is it waiting on?" [field], then the hint "Or split off a step you can do now.", then Save · **Split into steps** · Not now. Split into steps saves the reason if one was typed, then opens the existing split editor (`Db.splitCard`).
- The steps land at the top of Later as today, and the card stays in Waiting with its reason. The bar says "3 steps in Later". If Doing is now empty, the Doing screen already offers the top of Later, which are the new steps, so no new move logic is needed.
- Adviser rule 3 ("Still waiting on … for 7 days") gets the same Split into steps button.
- A card that already has open steps gets no split button. It shows "Next step: …" as now.

**Calmer drag across columns, two-stage (Jacek).** All numbers go in `Gesture.CFG`, and the pure function `Gesture.edgeSpeed(pos, size, armed)` returns px per second:
- **Time-based:** speed in px/s times the real time between animation frames (rAF timestamp), the same on 60 and 120 Hz.
- **Armed only by moving:** no edge pan until the finger has moved ≥ 24 px towards that edge since the drag began. A finger that starts in the zone must leave it, or move 24 px further into it. Then a 250 ms dwell in the zone before the pan starts.
- **Two stages in a 72 px zone:**
  - *Slow stage,* 72 to 24 px from the edge: 240 px/s, so a column takes about 1.4 s and you can let go where you want.
  - *Fast stage,* the last 24 px: 900 px/s.
  - Between them the speed ramps smoothly over 8 px, so there is no jump.
- **A tick (`A.haptic()`) when the placeholder enters another column**, so you feel each column pass without looking.
- The vertical list edge scroll gets the same rules (slow 200 px/s, fast 700 px/s).
- After the drop the board snaps to the column it is in (scroll-snap is turned back on, as now).
- Board pans by finger in gutters and headers stay native. Ask Jacek if those also feel too fast (`scroll-snap-type: x mandatory` jumps a whole column on a small flick; `proximity` would let it rest between columns).

### 11.3 Decided against

- A "focus length" setting in the menu: remembering the last length does the same with nothing to set (Jacek's choice).
- Writing the log into the note text: the note is the person's own text, and a written copy would go stale after a time correction. The log is drawn from the sessions instead.
- Asking what you will do *before* a focus: that is the friction being removed.
- Moving a split step straight into Doing: the empty Doing screen already offers it first, and an automatic move would surprise.
- Edge pan by column steps (one column per dwell): two speeds are easier to control and keep fine positioning.

### 11.4 Tests

1. **Core (`tests/run.sh`):**
   - `SessionLog.line`: a memo, no memo, a corrected session shows the corrected length, a session across midnight shows its start day, uncertain sessions have no line.
   - Session counting: stopped early counts, uncertain doesn't until kept, a running session counts, a parent sums its steps.
   - `Free.suggestMinutes` with the new presets.
   - **Upgrade:** a v3 database gains `memo` and keeps every session.
2. **Node (`tests/gesture.js`), `edgeSpeed`:**
   - 0 before arming, and for a finger that starts in the zone and doesn't move;
   - 0 during the dwell;
   - 240 in the slow stage, 900 in the fast stage, monotonic in between;
   - the same px per second at 60 and 120 frames per second.
3. **Browser (`tests/swipe_feel.js`):**
   - New drag cases with a long press near the right edge, then hold. Expected: no pan for 500 ms without movement; after moving 30 px towards the edge, the pan starts after about 250 ms at about 240 px/s; deep in the fast stage, about 900 px/s. Measure `board.scrollLeft` over time.
   - Start: one tap on "Start 20 min" calls `startTimer(id,'countdown',20)` and no dialog opens. "Other length" → 50 then the next Start says "Start 50 min".
   - End of a focus: the quiet note appears; Skip leaves the auto line, Save shows the memo in the Log.
   - Waiting note has Split into steps and opens the editor.
4. **Emulator smoke:**
   - A one-tap Start on a fresh card: the timer runs and no dialog appears.
   - Stop → the "What did you do?" note → type "smoke memo" → Save → the card panel's Log shows it.
   - A move to Waiting shows Split into steps.
   - The upgrade test from v0.3.0-beta1 checks the card and its sessions survive.
5. **Phone (Jacek):** does the drag pan feel controllable (slow and fast stages, the tick per column)? Does one-tap Start feel right? Is the after-focus question welcome or a nuisance? Do gutter pans also feel too fast?

### 11.5 Phases and model routing

| phase | what | who | release |
|---|---|---|---|
| E | one-tap Start + `focus_last` + Other length; first-step question removed from Start; schema v4 `memo`; `SessionLog`; Log list; after-focus quiet note; session counts (card, running, today); exports | Sonnet builds; **Opus** reviews the schema upgrade, the Timer/recovery path of the after-focus note, and that no time is invented | — |
| F | Split into steps in the Waiting note and adviser rule 3; `edgeSpeed` two-stage time-based pan with arming, dwell and column tick; swipe_feel drag cases; smoke; version 0.3.0-beta2 (versionCode 12), release notes, README | Sonnet builds; **Opus** reruns swipe_feel and tunes CFG | 0.3.0-beta2 via the manual release run on main |

**beta3 (Jacek, 2026-12-06: the pan is "a bit too fast").** Drag edge pan slowed by about a quarter: horizontal 180 / 650 px/s (was 240 / 900), the list 150 / 500 (was 200 / 700); measured 178 and 654 px/s. Finger pans between columns get `scroll-snap-stop: always`, so a flick moves one column at most. No other change. Not tested on a phone.

**0.3.0 (2026-12-06).** Jacek: "looks good", called final for others to test. Same code as beta3; version 0.3.0 (versionCode 14), published as a normal (not pre-) release; README points at it and at the latest release.

## 12. v0.4: a home-screen widget (Opus, 2026-12-06)

Brief: Jacek, after 0.3.0: "Do the widget now". The last big friction-cutter: see your #1 card and start it without opening the app.

### 12.1 Decisions

**One widget, one job: the next thing and its Start.** No list, no board, no statistics on the home screen. The calm rule holds: no counts of what is undone, no red.

| state | widget shows | taps |
|---|---|---|
| empty Doing | "Pick one thing to do" | anywhere opens the app (Doing) |
| ready (0.7: no number, "→ <first step>", button **Start**, see 18.8) | "#1 · <title>" and "Next: <first step>" if any; button **Start 20 min** (the `focus_last` length, as in the app) | title area opens the app; Start starts the focus on that card |
| ready, parent with an open step | "#1 · <parent>" and "Next step: <step>"; button **Start** | Start opens the app at Doing; the app's own Start moves the step into Doing, which stays in one place (JS) |
| running | "<title>", a counting clock (countdown: time left; stopwatch: time so far), "Session N on this card"; button **Stop** | title opens the app; Stop stops and logs (the app asks "What did you do?" when it is opened within an hour, as for any focus that ended while it was closed) |
| paused | as running, the clock still, "Paused"; button **Resume** | |

- **No ticking from the app.** The clock is a `Chronometer` in `RemoteViews` (`setChronometer` plus `setChronometerCountDown` for a countdown, API 24+). Android draws it, so the widget costs nothing while it runs. `updatePeriodMillis = 0`: no polling. The widget is redrawn only when something changes: every bridge call that changes the board or the timer, `TimerAlarm` at the end of a focus, recovery at app start, and `ACTION_APPWIDGET_UPDATE`.
- **The same rules as the app.**
  - Start from the widget calls the same `Db` start method as the bridge, with the same length rule (`focus_last`; free time from the calendar shortens it only if the calendar switch is on and the permission granted). It arms `TimerAlarm` exactly as the bridge does.
  - If a focus already runs on another card, the widget shows that one (running state), so it can never start a second.
  - Stop calls the same stop method. All writes stay single transactions with their `card_events` and session rows.
- **The pure part** goes in a new core class `WidgetModel.java` (no Android imports, in `tests/core.txt`). It takes the Doing cards in order (id, title, first step, open-step title for a parent), the open session (card, mode, planned, active seconds, running since elapsed or paused), `focus_last` and the session count. It returns the state, the texts, the button label and action, and the chronometer base and direction. Sentence-named core tests cover every row of the table.
- **Android side:**
  - `NextWidget extends AppWidgetProvider` (exported, filter `APPWIDGET_UPDATE` only) builds the views from `WidgetModel`.
  - Button taps go through explicit `PendingIntent`s (`FLAG_IMMUTABLE`) to a **non-exported** receiver `WidgetAction` with the actions START, STOP, RESUME. They carry the card id they were drawn for. The receiver re-checks against the database that the card is still #1 in Doing, or that the session is still open, and otherwise just redraws.
  - Opening the app uses an explicit activity `PendingIntent` (immutable).
  - `NextWidget.refresh(context)` is a static helper, called from the bridge after changes, from `TimerAlarm`, and from `onResume`.
- **Look:**
  - Layout `res/layout/widget_next.xml`, about 4×1 cells, resizable horizontally and vertically (`res/xml/widget_next_info.xml`, `minWidth` 250dp, `minHeight` 40dp, `targetCellWidth` 4 and `targetCellHeight` 1 for API 31+, `previewLayout` the same layout, a description "Your next thing and its Start").
  - Rounded background, light and dark through `values` / `values-night` colours using the app's palette. Button at least 48dp; text sized in sp so it follows the font size.
  - `contentDescription` on the title area ("Open Little Kanban: #1, <title>") and the button ("Start focus 20 min on <title>" / "Stop focus on <title>").
- **Notification permission:** a Start from the widget before the app ever asked for it starts the focus without a notification (the log is the same). The app asks the next time it opens, as now.
- **Version:** 0.4.0-beta1 (versionCode 15). No schema change.

### 12.2 Decided against

- A list widget (several cards): more to look at, `RemoteViewsService` plumbing. The app is one tap away.
- Swipe or done buttons on the widget: finishing deserves the app's Undo; the widget is for starting.
- A per-second update from the app: battery for nothing, since Chronometer draws itself.
- A lock-screen or notification-shade card: not asked for; the focus notification already exists.

### 12.3 Tests

1. **Core:** `WidgetModel`, one test per table row, plus: a running focus on another card wins over #1; the countdown base equals now + time left; the stopwatch base equals now − time so far; a paused focus has a still clock; a parent's open step text; an empty title is never shown as "#1 · ".
2. **Emulator smoke (CI):**
   - `adb shell am broadcast -a android.appwidget.action.APPWIDGET_UPDATE -n pl.littlekanban/.NextWidget`: the app does not crash and logcat shows no exception.
   - The provider is listed by `adb shell dumpsys appwidget`, or `cmd appwidget`, if available on the image.
   - Placing the widget and tapping its buttons needs a launcher and is not automated: said plainly in the release notes.
3. **Phone (Jacek):** add the widget, Start from it, lock the phone, check the clock and the end notification, Stop from the widget, open the app and answer "What did you do?". Also dark mode and a large font.

### 12.4 Phase and model routing

| phase | what | who | release |
|---|---|---|---|
| G | `WidgetModel` + tests, `NextWidget`, `WidgetAction`, layout and info XML, refresh calls, smoke step, version 0.4.0-beta1, release notes, README, help text | Sonnet builds; **Opus** reviews the exported/non-exported split, the `PendingIntent` flags, the re-check before any write, and that widget writes use the same `Db` paths as the bridge | 0.4.0-beta1 (pre-release) via the manual release run |

### 12.5 Status of phase G (Sonnet, 2026-12-06)

Built, awaiting Opus review and a phone: `WidgetModel` (core, `tests/T9.java`, every row of the table plus the 12.3 item 1 cases), `NextWidget`, `WidgetAction` (not exported, re-checks the database before any write), `Focus` (the one place that starts, pauses, resumes and stops a focus and arms the alarm; the bridge and the widget both call it), layout, info XML, light and night colours, smoke step (update broadcast, provider listed), upgrade test now from v0.3.0, version 0.4.0-beta1.
- Redraws: one place, `Db.changed()`, after board writes, undo, restore, session start, pause, resume and stop, and a change of `focus_last`; plus `TimerAlarm.handle` and `tick` (recovery, `onResume`).
- The length rule exists twice, as before: in the page (`startSpec`) and now in `WidgetModel.minutes` for the widget's Start. They must stay equal.
- Resources are read with `getIdentifier` because `build.sh` does not generate an `R` class.
- Not checked: the Java for the widget was not compiled locally (no Android SDK on the build machine); only CI compiles it. The button's label can be a little out of date when the calendar's free time changes, since the widget is not redrawn on a timer; the start itself uses the length of that moment.
- Placing the widget and tapping it was not tested on a phone.

## 13. v0.5: notes you can paste into and fold (Opus, 2026-12-19)

Brief: Jacek, 2026-12-19: "I need to be able to paste text or md notes and it should be foldable." Also: "this must be lean as possible" (now the first rule in CLAUDE.md). Plan only: approved as written here, nothing built yet. **Order:** first the phone test of 0.4.0-beta1 (release notes, 5 checks) and 0.4.0; then this phase.

**What the code does now (read 2026-12-19):** the note is a plain `<textarea id="sNote" rows="2">` in the card panel, without a length limit; nothing in it is formatted. Pasting already works: Share from another app puts the text into a new card's note in Later (`Capture`), and the keyboard pastes into the box. The board card at large density shows the note's first line (`Gesture.Dens.sub`). The Markdown export already writes the note under the card as "   - Note: ..." with every following line indented 5 spaces (`Export.java`).

### 13.1 Decisions

- **The note shows formatted; a tap on it edits.** In the card panel the note is drawn read-only. A tap on it, or the 48 px button "Edit note" (the tap alternative and the accessible name), shows the textarea in its place, focused; the textarea grows with its text (no fixed rows). Leaving the field (blur, Done, closing the panel) saves through the existing panel save and shows the formatted note again. An empty note shows only the textarea, as now.
- **A small Markdown subset, nothing else:**
  - `#`, `##`, `###` at the start of a line: a section that folds, drawn as a native `<details><summary>` (keyboard, TalkBack and the expanded state come with it). Sections start folded. A section runs to the next heading of the same or a higher level. Text before the first heading is always open.
  - Lines starting with `- `, `* ` or `1. ` (any number): a list; one level only, deeper indents shown as plain indented text.
  - `**bold**`, `` `code` ``, and fenced blocks (```) in a monospace block that keeps its line breaks.
  - A blank line ends a paragraph; a single line break is kept as a line break (people paste lines, not prose).
  - Everything else stays exactly as typed, `*` and `_` included. The note is never treated as HTML: the renderer builds DOM nodes with `textContent` only, never `innerHTML` of the note.
- **A long note without headings** shows its first 5 lines and a button "Show all (N lines)"; it is a view only, nothing is stored.
- **The board card's line** (large density) is the note's first non-empty line with its Markdown marks removed (`# Ideas` shows "Ideas").
- **Where it lives:** one new file `app/assets/md.js` (pure functions, no DOM in the parser: `parse(text)` returns blocks, `plain(line)` removes the marks; the page turns blocks into nodes), loaded by `index.html`, exported for node like `gesture.js`.
- **No change** to the database (the note is already TEXT), to Java, to permissions, to backup, CSV or the copy prompt. The Markdown export stays as it is: the note is indented under its card, so a pasted heading stays inside that card's list item.
- Version 0.5.0-beta1 (versionCode 16), `MainActivity.VERSION`, release notes, one sentence in How it works.

### 13.2 Decided against

- Remembering which sections were open: one more stored state for little gain; sections start folded every time.
- Checkboxes in notes: they would compete with first steps and Split, which already hold what is to be done.
- Tappable links: the app has no network permission; a link is shown as text and can be copied.
- A Paste button: the keyboard already has one, and Share covers pasting from another app.
- Tables, images, nested lists, a preview toggle, a Markdown toolbar.

### 13.3 Tests

1. **Node, `tests/md.js`** (names are sentences): a heading starts a folded section that ends at the next heading of the same or a higher level; text before the first heading is open; `-`, `*` and `1.` lines make one list; `**bold**` and `` `code` `` are found, a lone `*` is plain text; a fenced block keeps its lines and its marks; `<b>` and `<script>` come out as text; a note without headings over 5 lines reports its line count; `plain("# Ideas")` is "Ideas"; an empty note gives no blocks.
2. **Page, desktop Chromium at 390 px, light and dark:** a pasted Markdown note folds and unfolds by tap and by keyboard; Edit note → type → close the panel → the formatted note shows the change; the board card at large density shows the plain first line.
3. **Emulator smoke (CI):** set a note with a heading through the panel, reopen the card, the summary is there and no console error.
4. **Phone (Jacek):** paste a long Markdown note from another app via Share; fold and unfold; edit it with the keyboard open; large font; TalkBack reads a section as collapsed or expanded.

### 13.4 Phase and model routing

| phase | what | who | release |
|---|---|---|---|
| H | `md.js` + `tests/md.js`, the read/edit note in the card panel, the growing textarea, "Show all", the plain board line, smoke step, version 0.5.0-beta1, release notes, How it works | Sonnet builds; **Opus** reviews that no note text reaches `innerHTML`, the focus and tap alternative of Edit note, and that the diff adds nothing beyond 13.1 | 0.5.0-beta1 (pre-release) via the manual release run |

### 13.5 Status of phase H (Opus, 2026-12-19)

Built by the main session (not a Sonnet sub-session: Jacek asked for it directly). `app/assets/md.js` (`parse`, `inline`, `head`, `plain`, `first`, `FOLD` = 5; no DOM), `tests/md.js` (43 checks, picked up by `tests/run.sh`), the card panel's note view (`#sNoteView`, `#sNoteRow` with Edit note and Show all; the page builds nodes with `textContent` and `createTextNode` only), the growing `#sNote` (at most 60 % of the screen high, then it scrolls), the board line through `Md.first`, `summary` added to the focus trap's list, one paragraph in How it works, the smoke step (a note typed with a heading: folded after reopening, open after a tap), version 0.5.0-beta1 (versionCode 16), release notes, README line. Upgrade test still from v0.3.0 (no schema change).

Choices where 13.1 was open: a bare `#` or `#tag` (no space) is text, and a closing `##` is dropped only after a space (`# Learn C#` keeps its `#`); an unclosed fence runs to the end of the note; the blur saves through `saveText`, which now updates `S` so that closing the panel does not save twice; the switch back to the formatted note waits 200 ms, so the tap that took the focus away (Start, Finish, More) still lands on its button; a tap on a section name folds and never edits, and a tap while text is selected does not edit either.

Checked: 623 core, 132 gesture, 43 md checks; the page in desktop Chromium at 390 px, light and dark (32 checks in a cloud-session script, not in the repo: formatted view, folded sections, tap and Enter unfold, 48 px targets, HTML as text, edit, one save, empty note, Show all, plain board line, no page error). Not tested on a phone: the note with the soft keyboard open, TalkBack on a section, a long pasted note via Share.


## 14. v0.5 beta2: friendlier and less cluttered (Opus, 2026-12-19)

Brief: Jacek, testing 0.5.0-beta1 on his phone: "maybe the note shall be folding up and down when I press small triangle"; "if the text is longer and I paste new task why not place the beginning in the title and rest in the note"; "please declutter; reduce the size of buttons for starting 20 min, vertical padding; make interface friendlier". Under the lean rule: nothing new to learn, things removed or made smaller.

Measured on the page (desktop Chromium, 390 px, 2026-12-19): the Doing screen showed three blue Start buttons (#1 64 px high, 20 px text; #2 and #3 48 px) and three "Other length" links; the card panel's Start, Finish and More were 60 px high and "Start 20 min" broke over two lines; More... held 9 buttons in 6 rows.

### 14.1 Decisions

- **The whole note folds with its triangle.** A note of one line shows as that line. A longer note is one fold: its triangle and first line (without marks) show; a tap on the triangle or the line opens or closes the rest, drawn as before (its own sections fold inside). It starts folded. A small **Edit** (accessible name "Edit note", 48 px) sits at the right of the note in place of the "Edit note" row; a tap on the opened text still edits. "Show all (N lines)" is gone (the fold does its job), and with it `Md.head` and `Md.FOLD`.
- **A long paste into an add field becomes title and note.** In "Add something" (Doing), "Add a card" (board) and the one-field sheets (Add to Later, Note a thought): when the field is empty and the pasted text has more than one line or more than 80 characters, the field gets the beginning as the title and the rest is kept as the note; a quiet bar says "The rest goes into the note". The rule is `Capture.from` (the same as Share, through a new bridge call `capture`), changed for both: the title is the first line; a first line longer than 80 characters (was 200) is cut at its last space (when that is in its second half), and gets "…"; the note then starts with the WHOLE first line, so it reads whole, followed by the rest. A new bridge call `addCardNote(column, title, note)` adds with a note (one transaction, one `create` event, as `addToLater`).
- **Doing, calmer:**
  - One blue button on the screen: #1's **Start 20 min**, 48 px high and 17 px text (was 64 px, 20 px).
  - #2 and #3: a small outlined **Start** at the right of the card text (48 px target, aria-label unchanged: "Start focus 20 min on ..."), and no "Other length" (it is in their card panel).
  - The visible "#1 #2 #3" go (the order shows it; screen readers still hear "#1, ..."). Also on board cards.
  - Less vertical padding: card padding 14 px (#1) and 12 px (others), was 20 and 16; gap 10 px, was 12; #1's title 21 px, was 24.
- **Card panel:** Start, Finish and More 48 px high, 16 px text, Start wider so "Start 20 min" stays on one line. More... loses "Previous column" and "Next column" (Move to... does the same; Finish, Later and Wait are the swipes' tap alternatives).
- Version 0.5.0-beta2 (versionCode 17), release notes, README, How it works.

### 14.2 Decided against

- Remembering whether a note was open: it starts folded every time.
- Cutting the title at a sentence end: a first line is usually one thought; 80 characters at a space is predictable.
- Hiding Start on #2 and #3 completely: beta2 asked for one-tap Start on every Doing card.

### 14.3 Tests

1. Core (`T6`): a long first line is cut at a space before 80 characters with "…"; the note starts with the whole first line; a first line without a space in its second half is cut at 80; an emoji is never split; the old checks for short texts unchanged.
2. Node (`tests/md.js`): `Md.split` gives the first line without marks and the rest; a note of one line has no rest; a note whose first line opens a fence keeps the fence in the rest.
3. Page (desktop Chromium, 390 px, light and dark, cloud session): one blue button on Doing; #1's Start 48 px; no visible rank; the note folds and opens by its triangle; Edit edits; a paste of three lines into Add something gives the first line as the title and the bridge receives the rest as the note.
4. Emulator smoke: the note step holds as it is: "# Smoke notes" then "folded line" is now one fold named "Smoke notes" whose rest is "folded line", folded until the name is tapped.

### 14.4 Status (Opus, 2026-12-19)

Built as 14.1 says, plus one change found while looking at the screen: #2 and #3 put their small Start at the right of their text, so a slim card is one block (the Doing screen with three cards measured 450 px high instead of 690). Checked: 628 core, 132 gesture, 47 md checks; 34 page checks in desktop Chromium at 390 px, light and dark (cloud-session script, not in the repo). Not tested on a phone: paste from the phone keyboard's clipboard into the add fields, the small Start under a thumb, TalkBack on the whole-note fold.

### 14.5 0.5.0 (Opus, 2026-12-19)

Jacek: "Raise it now", before his phone test of beta2. 0.5.0 (versionCode 18) is beta2's code with the version raised and new release notes that say plainly what is untested on a phone (the widget included). Upgrade test still from v0.3.0, the previous final release.

### 14.6 Dictation: the rule on Add too (Opus, 2026-12-22; 0.5.1-beta1)

Jacek asked whether he can dictate. Yes, with the keyboard's microphone in any field (no permission in the app). He then asked for the title and note rule for dictated text. Decisions: when a card is added from Add something, Add a card or Add to Later and the field holds more than 80 characters (and no pasted note), `longSplit` sends it through `Capture` (bridge `capture`) as a paste is, so the title is the beginning cut at a space with "…" and the note the whole text; the bar says "the rest is in the note". The 200-character limit goes from Add something and Add to Later (it would cut dictation; the title is never longer than 81 characters after the split). The card panel's own title field keeps its 200. Checked: 8 page checks in desktop Chromium (cloud-session script), core and md suites unchanged. Not tested on a phone: dictation itself.

0.5.1 (versionCode 20): Jacek, "raise it to 0.5.1", before CI on 0.5.1-beta1 had finished; the beta was never released. Same code, version and release notes only.


## 15. v0.6: a to-do with no fuss, and short voice notes (Opus, 2026-12-23)

Brief: Jacek, using 0.5.1: "On first screen and widget I need to add a to do note with no fuss. Recording short notes. Please analyse if we can use a) whisper b) the great sound path we have developed in apk-flatraster sound only recorder." Q&A of 2026-12-23: a quick to-do lands at the top of Later; voice = both the text and the clean audio kept on the card; he speaks Polish and English; the widget gets + and 🎤.

### 15.1 Analysis

- **(a) Whisper on the phone: not used.** It needs the internet permission (model download) and onnxruntime-web (a 10+ MB library), both against this app's rules; the model is 41 MB (tiny int8) or 77 MB (base int8) against a 132 KB APK; QuickFilm's Whisper was never timed on his phone and its prompt is English-only; tiny and base are weak in Polish.
- **(b) The FlatRaster voice path (`pl.dyktafon`): used for the kept audio.** Pure Java, no library; clean audio (denoise, gate, automatic level, limiter); no text.
- **(c) Android's own speech recognizer: used for the text.** On the phone (`SpeechRecognizer.createOnDeviceSpeechRecognizer`, Android 12+); since Android 13 it can listen to audio the app supplies (`RecognizerIntent.EXTRA_AUDIO_SOURCE`), so one recording is both kept (through the chain) and turned into text; language detection between allowed languages since Android 14. **None of this is measured on his phone yet: step 0 checks it.**

### 15.2 Phases

| phase | what | release |
|---|---|---|
| I | **+** in the Doing header ("Add to Later", opens the existing one-field sheet) and **+** on the widget (opens the app with that sheet, the existing `ACTION_ADD` of the shortcut); smoke step; no permission | 0.6.0-beta1 |
| step 0 | a temporary Voice test in the menu: on-device recognizer availability and languages, the recognizer fed through a pipe in Polish, English and automatic, time from Stop to text, raw against chain-cleaned audio; `docs/speech.md` | 0.6.0-beta2 (his report decides phase J) |
| J | voice notes: `AudioRecord` 16 kHz, the FlatRaster chain into `files/voice/<id>.wav`, the recognizer's text through `Capture`; schema +1 `voice_notes`; 🎤 in the Add to Later sheet and on the widget (`VoiceActivity`, saves without opening the app); ▶ lines in the card panel; `RECORD_AUDIO` at the first 🎤; audio files not in the backup (said plainly) | 0.6.0-beta3 |

### 15.3 Status of phase I (Opus, 2026-12-23)

Built: `#add` in the header (Doing only; the board has a field in every column), opening `openAdd()`; `w_add` on the widget (`NextWidget.add`, request code 110, `MainActivity.ACTION_ADD`); How it works, README, smoke step (header + → type → Enter → the card is on the board), version 0.6.0-beta1 (versionCode 21). The view and menu icons keep their places (the smoke test taps them by position). Checked: core 628, gesture 132, md 47; 10 page checks in desktop Chromium, light and dark. Not tested on a phone: the widget's + (needs a launcher).

### 15.4 Step 0 built (Opus, 2026-12-23): the Voice test

"dread" in his brief is **DRED**, the neural speech coder of Opus 1.6.1 that FlatRaster's voice track uses (`libdred.so`, about 510 bit/s at q9, so a minute is about 4 KB). Step 0 uses FlatRaster's voice chain only; DRED is a phase-J question for him (it is a native third-party library, against this app's rule, but it would let the recordings fit in the backup).

- Copied unchanged from FlatRaster `src/pl/dyktafon/` (apk-codec2flatraster 41900a2; `VoiceChain` again from ec2aa4b, 0.50.1, in 0.8.0-beta2, section 23), only the package line differs: `Denoiser`, `VoiceChain`, `Vad`, `Limiter`, `Compressor`. `VoiceClip` builds the chain as FlatRaster's `VoiceBridge` does with Codec2 Recorder's defaults (16 kHz, 40 ms chunks, ceiling 18000), writes WAV and pipe bytes; `tests/T10.java` (11 checks: WAV header, the ceiling holds on a loud voice, a quiet voice is raised, the pause after it is 12 dB under it, same sound twice).
- `VoiceTest` (Android, temporary): records 5 s (`AudioRecord`, VOICE_RECOGNITION, 16 kHz), cleans it, keeps `files/voicetest/raw.wav` and `clean.wav`, then runs the recognizer through a pipe: on-device and default, clean and raw, pl-PL, en-US and auto (detection and switch between pl-PL and en-US on Android 14+); each line gives the text, confidence, detected language and the time from the end of the sound to the answer. Also: installed and downloadable languages, `triggerModelDownload` for both, the system voice screen in Polish and English. The page shows the report and copies it. Menu entry **Voice test**; microphone permission at the first Record; `<queries>` for the recognizer.
- Facts and traps: `docs/speech.md`. Smoke: grants the microphone, records on the emulator, checks for no crash, prints the report lines from logcat.
- Version 0.6.0-beta2 (versionCode 22). Phase J waits for his report.

### 15.5 Phase J built (Opus, 2026-12-23): voice notes with DRED

His decision (2026-12-23), before his Voice test report: "Use DRED, recordings in the backup, assume English dictation for now". So the Voice test (15.4) is removed again and phase J built on reasoning, not on a measurement of his phone.

- **Third-party code:** Opus 1.6.1 with DRED, copied unchanged from FlatRaster (`third_party/opus-1.6.1`, `COPYING-opus`, `opusflags.sh`); `jni/dredjni.c` copied with only the JNI class name changed; `DredLib.java` copied (package, constants from `VoiceNote`). `build.sh` builds `libdred.so` for arm64-v8a and x86_64 with the NDK (android26); no armeabi-v7a, so 32-bit phones get no voice notes (`Voice.available()` false, 🎤 hidden). CLAUDE.md records the exception to "no third-party libraries".
- **Recording (`Voice`):** `AudioRecord` 16 kHz, VOICE_RECOGNITION, 40 ms chunks: raw to the recognizer's pipe (Android 13+, `EXTRA_AUDIO_SOURCE`, one segmented session ended by closing the pipe, `EXTRA_SEGMENTED_SESSION`), clean (FlatRaster chain, `VoiceClip.chain()`) to DRED q4 (`VoiceNote.Q`, "best", about 1.1-1.3 kbit/s). Raw to the recognizer because recognizers are trained on plain microphone sound (not measured). On-device recognizer when present, else the default one; English (`Voice.LANG`). Language missing: `triggerModelDownload` once and the note says so. Stops after 1.5 s of no voice once speech was heard (the chain's Vad, which itself holds 1 s), after 8 s with no speech, at 60 s, or on Stop (`VoiceNote.Stopper`). Words wait at most 8 s after the sound ends.
- **Saving (`Voice.save`):** words → `Capture.from` (title and note, as a paste); none → "Voice note 14:05". `Db.addVoiceToLater`: card at the top of Later, `voice_notes` row, `voice` event, one transaction. Schema 5: `voice_notes(id, card_id, created, ms, text, audio)`, `audio` = base64 of the .dred stream (Codec2 Recorder's layout), so `Backup` (numbers and text only) carries it with no new format; a voice note must point to a card (checked like card_events).
- **Page:** 🎤 Record in Add to Later (the + sheet), with a level bar, ■ Stop, Close = throw away; saved → "Added to Later: <title>" (no Undo: there is nothing to undo). Card panel: one row per note, ▶ m:ss · day time (Play/Stop, `Voice.Player` streams decoded seconds to `AudioTrack`), Delete (asks; the words stay).
- **Widget:** 🎤 (`w_mic`) opens `VoiceActivity` (dialog theme, not exported): records, saves, toasts "Added to Later: …", finishes; leaving the window stops and saves; Back/Cancel discards.
- **Left out on purpose (lean):** the system voice screen for Android 12 and older (there: sound only, no words), voice notes in the Markdown/CSV exports, a mark on board cards that have a recording, Polish.
- **Tests:** core 652 (T10: pipe bytes, chain, stream format, stop rule, titles, backup with a voice note), `tests/dred.sh` 8 checks (the real JNI file on the PC: 5 s of a voice-like sound = 6 blocks, 703 bytes; played back loud in the voice, quiet in the pause; another bitstream refused), 20 desktop page checks (scratchpad `vnote.js`), smoke: + → 🎤 Record → 3 s → Stop → "Voice note HH:MM" in Later → Play, no crash. Version 0.6.0-beta3 (versionCode 23).
- **CI:** 92ef60f build green (DRED checks in CI: 5 s = 705 bytes, 1128 bit/s; APK 4,175,105 B with `libdred.so` 2,463,360 B arm64-v8a and 2,528,320 B x86_64), smoke failed: the panel showed no Play, because a card opened from the board passes its id as text and a `@JavascriptInterface` `long` reads text as 0 (fixed 63ae937, `+S.id`). 63ae937: the emulator (`-noaudio`) ended the note by the 8 s rule before the test tapped Stop; saved correctly, the step now accepts it (4756a1c). **4756a1c green** (run 51279567668): + → 🎤 Record → Stop → "Voice note HH:MM" in Later → ▶ Play, no crash; upgrade from 0.3.0 passed.
- **Not tested:** words from a real recognizer (the emulator has none), the sound on a phone (only synthetic sound on the PC), DRED speed on a phone, the widget's 🎤 (`VoiceActivity`), the microphone permission dialog, restore of a backup with voice notes on a phone.

## 16. Calmer menus, and a voice note on every card (2026-12-23, 0.6.0-beta4)

His words: "I need you to think how to declutter the menus. I want each note to have the possibility to take voice notes".

### 16.1 What was cluttered, and the rule used

Every action was a boxed button of the same weight, some actions were offered twice, and every sheet spent a full row (two sheets: two buttons) on Close. The rule: nothing is removed from the app; one Close per sheet, top right (Back and a tap outside still close); an action is offered once per sheet; boxes only for what is done to a card, plain rows for places to go; rarely used things fold.

| sheet | before | now |
|---|---|---|
| Menu | 6 boxed buttons + Close | a plain list, the most regular first (Weekly review, Statistics, Backup & export, Edit columns, Free time from my calendar on/off, How it works), ✕ |
| Card | title, step, note, Start/Finish/More, Other length, Close (6 rows) | title ✕, step, note 🎤, Start ▾ Finish More (4 rows); ▾ is Other length |
| Card, More | place line, Up/Down, Later/Wait, Plan, Split, Move to…/Archive, and a second list of columns | place with ↑ ↓ in one row; one button per column (→ Later, → Waiting, his own columns); Split, Plan, Archive |
| Backup & export | 6 equal buttons, 2 Close | Save a backup, Restore; "Export for other apps" folds Markdown and the three CSV files |
| Statistics, Edit columns, How it works, Weekly review | Close as a box, Statistics twice | ✕ |

→ Finished is not in More: Finish is in the panel. The ids and accessible names are kept, so TalkBack names did not change.

### 16.2 A voice note on every card

🎤 beside the note of every card (hidden when the phone has no DRED library). A tap saves the text being typed, then records at once with the same rules as in Add to Later; Stop, or Cancel to throw it away. The words go to the end of the card's note as a paragraph of their own (`VoiceNote.addWords`), the recording is listed under the note, in one transaction with a `voice` event (`Db.addVoiceToCard`); no words: only the recording is kept and the message says why. No new table or permission. No Undo for it (Delete removes the recording, Edit the words). `voiceStart(card)`: 0 = a new card in Later.

### 16.3 Left out

The Doing screen keeps its "Other length" link (it is not a menu). No mark on board cards that have a recording.

### 16.4 Status

61676b6: CI green (run 51437617072; the smoke test recorded a second voice note on a card: 2 recordings kept), released as v0.6.0-beta4 (run 51439663263, APK 4,175,105 B, sha256 87bc5fd0...). Not tested on a phone: all of it, with real recognizer words the most important. Known test noise: `swipe_feel.js` "(a) fast flick right 60 px in 80 ms" fails now and then in the cloud session (4 of 5 runs on the beta3 page, 1 of 5 on this one; `gesture.js` unchanged). CI skips `swipe_feel.js` and `start_feel.js`: Playwright is not installed there, so they only run in the cloud session.

## 17. For a stressed person: write it, say it, a deadline, 20 minutes (2026-12-24, 0.7.0-beta1)

His words: "raise it to 0.6.0 think how to further make it easy to use by a stressed person. Make a note quick what to do. Add a deadline. Record quick. Start a 20min timer. I find it 20 min best". 0.6.0 is 0.6.0-beta4 released as it was (23d1507); this section is the next beta.

### 17.1 The idea

Under stress a choice costs more than a tap. So: the two ways to get something out of the head are always in the same place, under the thumb, one tap each; the next step (20 minutes) is offered on the same sheet; everything else is optional and can be left empty.

| he wants to | before (0.6.0) | now |
|---|---|---|
| write a to-do | + in the top corner | **＋ To-do**, a big button at the bottom of Doing |
| say a to-do | +, then 🎤 Record | **🎤 Say it**: records at the first tap |
| start on it at once | save, find it in Later, open, Start | **Start 20 min now** in the same sheet: the card goes to the top of Doing and the focus starts |
| give it a day | not possible | Today, Tomorrow, Pick a day; or the words "by Friday" |
| start a focus | Start with the length used last | Start is always 20 minutes |

### 17.2 Decisions

- **20 minutes always.** The pref `focus_last` is no longer read or written; Other length is for one focus. The shortening to calendar free time stays (that switch is off by default).
- **Deadline = one day per card**, `cards.due` TEXT "2026-12-26" (schema 6; a day, no time, no zone), with a `due` event, in Undo, the backup and the Markdown export. This reverses "no due dates" of the lean rule, on his word.
- **From words:** `Due.fromWords`, only after "by" or "due" (today, tonight, tomorrow, a weekday, a day with its month), in what he writes in the to-do sheet or says for a new card, also from the widget. "Read Friday's paper" and "Wait until Friday" set nothing. A weekday is the next one, today included. A tapped day wins over the words. The words stay as he wrote them, and the message after saving names the day, so a wrong guess is seen. Shared texts, notes and voice notes added to a card never set a deadline.
- **Where it shows:** under the title on cards; at the top of Doing for what is due by tomorrow or late and not already among the three cards there (two rows, then "N more due by tomorrow"); with nothing in Doing, Later is offered in the order of deadlines. Amber, never red; "was due Tue 22 Dec", no "overdue". Finished cards show none.
- **In the card:** a Deadline button beside the first step, no extra row.
- The + in the header and 🎤 Record in the add sheet are gone: the bottom buttons do both. The bar after saving a to-do no longer shows an Undo (it never undid anything).

### 17.3 Left out

No alarm or notification for a deadline (say so if a quiet one in the morning would help), no time of day, no repeating, no deadline in the widget or the statistics, no reordering of cards by deadline, no "Start" in the message after a voice note.

### 17.4 Tests

Core 683 (T11: 19 sentences read or not read as a deadline, labels, backup of schema 6 and of older ones; T9: 20 minutes), `start_feel.js` (Start stays 20 after 50 minutes and after a stopwatch), page checks at 390 and 320 px, light and dark (scratchpad `v8.js`), smoke: "Pay the gas bill by tomorrow" typed in To-do is due tomorrow at the top of Doing; Say it records with one tap. Not tested on a phone: all of it; the phone's day picker and spoken days need one.

### 17.5 Status

eba95f9: build green, smoke failed: the test tapped Undo at a fixed place, which is now 🎤 Say it (its search for the Undo button looked only at `content-desc`, and the WebView gives the name as `text`). The test now finds the button; the app is unchanged.

## 18. One card at a time: legible, calm, on time (2026-12-25, 0.7.0-beta2)

His words: "Please spend more thought on improving UI. Legibility, use under stress, usefulness, leanness. What other features are missing that would facilitate effectiveness." The first part is built here; the second part is answered in 18.5 as proposals, nothing of it is built.

### 18.1 Measured first

Every text, colour and button that is visible on a screen of 390 by 844 px, light theme, with the same test board (scratchpad `audit.js`), beta1 against this version:

| screen | texts under 16 px | texts under 7:1 contrast | words | buttons and fields |
|---|---|---|---|---|
| Doing | 11 of 27 → 0 of 28 | 17 → 0 | 78 → 69 | 16 → 16 |
| a running focus | 11 of 29 → 0 of 12 | 15 → 0 | 81 → 23 | 17 → 8 |
| the end of a focus | 4 of 22 → 0 of 14 | 11 → 0 | 73 → 38 | 15 → 10 |
| a card | 3 of 18 → 0 of 13 | 6 → 0 | 35 → 28 | 17 → 15 |
| a card with More | 4 of 26 → 0 of 24 | 8 → 0 | 51 → 43 | 24 → 23 |
| empty Doing | 7 of 20 → 0 of 21 | 9 → 0 | 52 → 52 | 15 → 13 |

The clock of a running focus was 20 px and is 84 px. The help screen shows 96 words when it opens (it showed about 700; now 617 with everything unfolded). The same check at 320 by 640 px in the dark theme and at 1.3 times the font size: no text under 16 px (times the zoom), none under 7:1, no button under 48 px, nothing cut off or running off the side. Chart labels in Statistics stay at 13 px and tables at 15 px.

Found after the release of 0.7.0-beta2, because the sample cards had neither: code inside a note and the round letter of a split card were 15 px. Both are 16 px since; it comes with the next version. The letter's contrast is 4.9:1 to 8.2:1 (8 colours, both themes): above the 4.5:1 of the accessibility norm, below the 7:1 of everything else, because the eight colours must also differ from each other.

Three faults were found on the way, all older than beta1: the bell of the 20 minutes could come late with the phone locked (18.3); "Break 5 min" had no bell at all; the phone's Back left the app even with a card open.

### 18.2 The idea and the decisions

One question per screen, one blue button per screen. Under stress he should not have to read, choose or remember.

- **A running focus shows only its card:** the title, the first step, the time left (as large as the screen allows), Pause, Stop, Finish. To-do and Say it stay at the bottom for a thought in the middle; To-do then says "The focus keeps running", and the note says during which focus it came.
- **The end of a focus is on the same card:** "20 min done", "What did you do?" (optional, his choice in 11.2, kept), **20 min more**, Break 5 min, Finish, Back to Doing. Whichever button is tapped, the words are kept. A focus he stopped says "10 min done", never that something is missing. Asked only after a minute or more, and only for an hour (beta1: always, for 12 hours): a focus under a minute was a slip, and yesterday's question is noise.
- **Finish during a focus** stops, logs and finishes the card with one tap; Undo brings the card back (beta1 asked first).
- **A break** has its own clock and rings when it is over.
- **The Doing list:** the first card is large with a full-width Start 20 min; every other card is one slim row with the one line that matters most (its deadline, else its next step, else its sessions). A card due by tomorrow comes right after the first; one that waits says on what and has no Start. A link at the bottom appears only when there is something behind it: no "Finished today 0". "Other length" left the first screen; 10, 50 and the stopwatch are in the card under More.
- **To-do** asks "What is there to do?" as the label of its one field. Closed without Save, the words are still there next time.
- **The card:** the title and the first step are shown whole, on as many lines as they need. Start, Finish and More stay in sight while the card scrolls. The Log is one folded line, "Log · 2 sessions · 40 min".
- **Back** closes the question, then the card, then the board, and only then leaves the app.
- **The Undo bar** stays for eight seconds (it was four): a slip is noticed late when one is tired.
- **Rules from now on:** text he reads or taps is 16 px or more and 7:1 or more against what is behind it (WCAG AAA asks 7:1); one blue button on a screen; the view button carries a word ("Board", "Doing"), not only an icon. `tests/start_feel.js` checks this on six screens at two sizes.

### 18.3 The bell is exact now

The alarm of the 20 minutes was inexact. Android's own page says such an alarm comes "within one hour of the supplied trigger time, unless any battery-saving restrictions are in effect" (https://developer.android.com/develop/background-work/services/alarms/schedule), so with the phone locked 20 minutes could ring as 40. How late it really was on his phone was not measured. A timer that may be late has to be watched, which is what it should save him from; so section 5's "no exact-alarm permission" is reversed: `setExactAndAllowWhileIdle`, with `USE_EXACT_ALARM` (Android 13 and newer, given at install, nothing is asked) and `SCHEDULE_EXACT_ALARM` on Android 12. The log never depended on the alarm and still does not.

The bell is an ordinary notification with the phone's own sound. A phone on silent stays silent; that is kept, in a meeting it is right.

Should the app ever go to Google Play: Play accepts `USE_EXACT_ALARM` only for apps whose core function needs it and names calendars and alarm clocks (https://developer.android.com/about/versions/14/changes/schedule-exact-alarms); a focus timer would have to argue its case or ask for the other permission.

Xiaomi's Android (his phone) may still stop an app in the background, and then no alarm rings, exact or not. Pages for users name three settings: Autostart on, Battery saver "No restrictions", the app locked in the recent apps (https://dontkillmyapp.com/xiaomi, https://beyondalarm.app/blog/xiaomi-alarm-not-going-off). Not measured on his phone; the help and the release notes say what to set when it does not ring. Android has no public way for an app to ask for Autostart, so a line of text is all it can do.

The rule "no reminders" stands: the app rings only for a time he started himself.

### 18.4 What the evidence says, and what is only my judgement

Read as search summaries and abstracts, not as full papers.

- Larger text reads better up to 18 pt (https://www.slideshare.net/slideshow/make-it-big-the-effect-of-font-size-and-line-spacing-on-online-readability-62004998/62004998). Hence 16 px as the floor and 18 px or more for what matters.
- "When this, then I do that" plans work: 642 tests, d = .27 to .66 (https://informahealthcare.com/doi/full/10.1080/10463283.2024.2334563). The first step on the card is the lean form of it, so it is now shown whole, also while the time runs.
- Notifications cost attention even when they are not answered (https://www.eurekalert.org/news-releases/595284). Hence no new ones except the two bells he starts himself.
- Pomodoro is mixed: better mood and similar work in less time in one study (https://pubmed.ncbi.nlm.nih.gov/36859717/, n = 87), faster fatigue and the same completion in another (https://pmc.ncbi.nlm.nih.gov/articles/PMC12292963/). Hence 20 min more is as near as the break.
- Fewer choices on a screen: disputed (a meta-analysis found a mean effect near zero, https://ideas.repec.org/a/oup/jconrs/v37y2010i3p409-425.html). That one card is calmer than a list is my judgement; he decides on the phone.

### 18.5 What is missing for effectiveness: proposals, not built

In this order; the first is the one to do.

1. **The time left on the lock screen,** as one quiet notification with Pause and Stop while a focus runs. Now the time is visible only in the app and on the widget, so to see it he has to unlock the phone, where everything else waits too. How: one ongoing notification that counts down by itself (`setUsesChronometer`, `setChronometerCountDown`); on Android 16, which his phone has, as a Live Update: at the top of the lock screen and as a small timer in the status bar (https://developer.android.com/develop/ui/views/notifications/live-update, read 2026-12-25; meant for things that are ongoing, started by the user and time-sensitive). `POST_PROMOTED_NOTIFICATIONS` is given at install, so nothing is asked. Whether Xiaomi's Android shows it that way: to be tried. What it costs: one silent notification channel, one line in the manifest, a Pause beside the Stop and Resume that `WidgetAction` has; no new screen, setting or database column.
2. **A deadline seen without opening the app:** one line on the widget, "Due tomorrow: Pay the gas bill". Now a deadline shows only inside the app. A notification on the morning of the day would do the same more loudly, but it would reverse "no reminders", so the widget comes first.
3. **"Save a backup" on the last page of the weekly review.** The board exists only on this phone, and nothing says when it was last saved: a lost phone is a lost board, and a board he cannot trust will not be used. The button is in the menu already; the review is where he would meet it once a week.
4. **"Next small step" at the end of a focus,** so that the card is ready to be taken up again. A plan to resume lowers the pull of the unfinished task (https://www.washington.edu/news/2018/01/16/task-interrupted-a-plan-for-returning-helps-you-move-on/). It would share the place with "What did you do?", which he chose.
5. **Silence during a focus.** Needs the Do Not Disturb access, and a phone that stays silent by mistake is worse than an interruption.

Not now: repeating to-dos, tick boxes in notes, search, automatic backup. A habit instead of a feature: write tomorrow's to-dos before going to bed (people who did fell asleep about 9 minutes sooner, n = 57, https://pmc.ncbi.nlm.nih.gov/articles/PMC5758411).

### 18.6 Tests

On the PC: core 696, gestures 132, Markdown 47, `start_feel.js` rewritten (43 cases at each of two sizes: one tap to start, the one card, pause, a thought during a focus, a slip, the end and its words, the break, the card, Finish and Undo, a pasted text kept after Close, Back, readable and nothing cut off), `swipe_feel.js` 38 (18.9). The last two need Playwright and are skipped in CI. Reading the code again found two faults of the new screens before they went out, each with its test now: words typed at the end of a focus went to the next focus when that one was started and ended from the widget, and a pasted text was lost when To-do was closed. In the emulator (CI): the to-do from an empty app, the one card, the alarm is exact (`dumpsys alarm`, window 0), Back on the board, on a card and out of the app, a focus of 70 seconds with its words in the Log, both themes. A manual run with "bell" ticked also waits for the end of a break with the screen off and the phone in deep sleep, and prints how late it rang; "api" chooses the Android version (36 is Android 16, his phone's).

Not tested on a phone: all of it, above all whether Xiaomi's Android lets the 20 minutes and the break ring with the phone locked (a plain Android 16 does, 18.7), and the widget on his launcher.

### 18.7 Status

d6ce90d: build green; in the emulator every check of the new screens passed, twice, and the alarm is exact (`window=0 exactAllowReason=policy_permission`), but the upgrade test failed. Cause: the test, not the app. It tapped Stop in 0.3.0 at a place 58 px above the button, so the old focus was still running after the upgrade; earlier versions showed the list then too and the test passed, this one rightly shows only the running focus. The test now stops the old focus for real and prints the screen when something is missing. The pictures in the README are new (the old ones were from 0.5).

10bbf23: the same result, and the printed screen named the rest of the cause: at the first Start 0.3.0 asks for the permission to send notifications, and that question covered its Stop button. The test allows it beforehand now. A focus that was still running in 0.3.0 did survive the upgrade both times.

a42dc4d (0.7.0-beta2 as released): green at the first try, run 51735720788: the upgrade from 0.3.0, the exact alarm, the one card, Back, a focus of 70 seconds with its words in the Log, the deadline from the words, two voice notes, both themes. The end of a 5 minute break, screen off (release run 51735725623): the bell came 1 s after its time. That run was not in deep sleep, though: the emulator's Android has it switched off ("Unable to go deep idle; not enabled"). `tests/smoke.sh` switches it on now and prints the state it really had. Measured again so (run 51738134295, Android 14): asleep from start to end (`IDLE`), the bell came 2 s after its time, looked for every 2 to 3 s. The whole test also ran on Android 16, the version of his phone (run 51738484751, the same app files as the release): green at the first try, with the upgrade from 0.3.0, the exact alarm, Back, and the bell 2 s after its time in deep sleep.

0076018 (the two texts of 15 px, README): green, run 51739160599.

### 18.8 The widget

Drawn on the PC by Android's own layout code (Robolectric with native graphics, Android 15; not in the repository), from the real `widget_next.xml` through `NextWidget.views`. Card: "Write the grant report", first step "Open the draft and fix section 2".

| | before | now |
|---|---|---|
| title seen, 350 dp wide | "#1 · Write th…", 8 of its 22 letters | all 22, on two lines |
| title seen, 290 dp wide | "#1 · …", none | all 22, on two lines |
| step and button | 13 sp and 14 sp | 16 sp |
| the clock of a running focus | 22 sp; on a cell 76 dp high cut through the middle | 28 sp bold, whole; smaller where there is less room |
| texts cut in 4,200 layouts (290 to 400 dp wide, 56 to 158 dp high, font 0.85 to 2 times, five states) | 1,315 | 0 |

- The number before the title said nothing (the widget only ever shows the first card), "Start 20 min" said what is always so, and "Session 2 on this card" is not needed while working: all three gave their room to the title and the clock. Another length than 20 is still named: "Start 10 min".
- `WidgetModel.fit` decides how many lines are shown and how large the clock is, so there is never half a line. It goes by the size the launcher reports and by the phone's own font, which `NextWidget` measures (some makers' fonts are higher than Roboto). Resizing the widget draws it again.
- A title longer than two lines still ends in "…"; a tap opens the app.
- Not tested: a real launcher. If one reports a wrong size, the worst case is a cut line, as before.

### 18.9 A quick swipe

The page took the time of a touch when its code ran, not when the finger moved, so on a busy computer a quick swipe looked slower than it was. Measured in desktop Chromium with a finger of 60 px in 80 ms: 8 of 32 swipes missed (6 of them with the processor busy), now 0 of 32. The page uses the time Android gives each touch (`e.timeStamp`). The test's finger sends exact times too: it needed up to 103 ms for its 80, so `swipe_feel.js` failed by chance.

## 19. The widget with words, and a long note (2026-12-25, 0.7.0-beta3)

His words: "Work on a widget. What functionalities would you add? Quick dictate task or record longer speech then it goes to notes. Pomodoro 20 min". The widget had 🎤, + and Start already. Three gaps were behind it:

- **A longer speech could not be recorded:** a note ended after a pause of 1.5 s and at one minute. The 🎤 window now has **Long note**: pauses do not end it, only Stop or 10 minutes (about 100 KB in the backup, reasoned from 10 KB a minute). The words go through `Capture` as before: the beginning is the title, all of it is the note. One microphone, not two: a short task needs no choice. The screen stays on, because the screen going off ends a note; turning the phone no longer starts a second recording.
- **Words after the first pause:** a recognizer may end its session at a pause. In a long note the next one is started and takes over the sound. The sound goes to it on its own thread with a minute of room, so a slow recognizer cannot hold up the microphone (before, it could after about 2 s). One that lasted under 2 s without a word is not followed.
- **The buttons were signs and Start did not say 20 minutes.** Two cells high (`WidgetModel.high`) the widget has a row of buttons: **+ To-do**, **🎤 Say it**, **Start 20 min**, the words of the app's own dock. Where there is less room: "▶ 20 min", then "Start", then + and 🎤 without words. One cell high it is as before. A newly placed widget is two cells high; one already placed is pulled higher by its lower edge.

No new permission, screen, setting or column.

**Drawn on the PC** by Android's own layout code (as in 18.8): 1,700 layouts of the high form, 250 to 400 dp wide, font 0.85 to 2 times, five states. A text or button is cut only at 250 dp with the font doubled, in the paused state (10 layouts). At 350 dp and the usual font everything is shown with "Start 20 min".

**Not tested:** a real launcher, and real speech: the emulator has no recognizer, so whether the words of a long note are complete is known only on the phone. The sound is kept whole either way.

**Proposals, not built:** the break on the widget (Break 5 min after a focus and its clock; now it is only in the app); the line "Due tomorrow" (18.5, 2); Long note in the app's own Say it.

**Status:** 57981a3 green on Android 14 and 16 (runs 51757039346, 51757041835): the 🎤 window opens, Long note goes on after 10 s of silence, Stop makes a card in Later.

## 20. The first card can be put second (2026-12-25, 0.7.0-beta4)

His words: "my first reaction on a welcome screen was to move the first task to be the second. Can we make it possible to change the order in the first card?" It was possible only in the card, under More, or on the board: section 10.2 left dragging out of Doing.

- **↓ beside Start 20 min** on the first card, only when there is a second one: one tap, with Undo.
- **Hold a card and drag it** up or down, as on the board (the same hold of 0.4 s, the same code). Only the cards of the Doing column: a due card from Later or Waiting that shows here has no place in this order. A quick vertical move still scrolls; a slow press on Start is still Start. A card put back where it was changes nothing and writes nothing (now also on the board).
- The widget follows, because it shows the first card.

Tests: `start_feel.js` 104 cases (↓ and Undo, drag down and up, no hold no drag, a Waiting card, put back, a slow press on Start), gestures 134. Looking at a picture of the drag found the dragged card invisible (a style of `.dcard` won over `.dragclone`); the test checks now that it is under the finger. Not tested on a phone.

**Status:** e52e4f1 green on Android 14 and 16 (runs 51759037874, 51759040376), released as v0.7.0-beta4 (run 51781291719).

## 21. Sending a card or a recording (2026-12-25, 0.7.0-beta5)

His words: "Can we send notes and voice notes easily? Share button in each case? A round one with a symbol?"

- **A card:** a round button beside the ✕ of the card sends its title and note as text, as they stand in the fields. A title that is only the beginning of its note (a dictated text) is not sent twice.
- **A recording:** a round button on its row sends it as "Voice note 25 Dec 14.05.m4a". The DRED stream is decoded and written by Android's own AAC encoder (48 kbit/s, so about 0.36 MB a minute, reasoned from the rate). No library, no permission.
- Both open Android's own share sheet. The app itself is left out of it.
- The file lies in the app's cache; only the app he chooses may read it, only that file (`SendFiles`, not exported). Files older than an hour go at the next share.

He also asked for a tiny exe that plays the recordings on somebody else's PC. Not built: an .m4a plays everywhere as it is, and mail and Windows distrust an unknown exe.

**Status:** c24fb3f green on Android 14 and 16 (runs 51786603010, 51786605533), released as v0.7.0-beta5 (run 51819635684). The runs before it failed only in the smoke test: the note is one Tab further since Share is in the panel. Not tested on a phone, and the shared sound was not heard.

**Phone test (2026-12-25), his words:** "All four work, release stable 0.7.0". The four: a shared recording plays and sounds right where it arrives; a shared card's text; a two minute long note with pauses; the bell with the phone locked. 0.7.0 is beta5 with only the version changed.

## 22. Long conversations (2026-12-25, 0.8.0-beta1)

His words: "I need the voice note to record long conversations", "And transcribing along the way too. Make the notes land in md in a folder", "Dividing it in sections is ok with me but I need 2 hrs meeting to fit as note". I had advised against it; he needs it.

- **Long note goes up to 3 hours,** from the widget's 🎤, from Say it and from 🎤 in a card. `VoiceService` keeps it going with the phone locked or another app in front.
- **Permissions:** three more, all given at install without a question: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `WAKE_LOCK`. Android offers no other way to listen with the screen off, and it demands the notification (a clock and "Stop and save", no sound).
- **One card, one note.** The words are written once a minute, each 15 minutes under a heading with the time ("## 14:05"), which folds. The sound of each 15 minutes is a recording of its own in the same card, with the same time, cut in a pause when there is one within 10 s.
- **Why parts of the sound:** if the phone gives up, at most 15 minutes of sound and a minute of words are lost; a part can be found, played and shared; and Android can't read a database row over 2 MB, which about 2.5 hours in one piece would be (reasoned from 1330 bit/s as base64).
- **The file:** the whole text is also "2026-12-25 14.05 Long note.md" in the phone's `Documents/Little Kanban`, rewritten once a minute. No permission and no setting (Android 10 and newer). Only long notes go there; short ones and other cards do not.
- **A recognizer that fails** is started again, later and later (at most a minute apart), up to 30 times in a row.
- **Nothing is thrown away by a slip:** Back, Hide and the lock only hide the window. To throw it away, stop and delete the recordings or archive the card.
- The page adds words that arrived while a card was open to what he typed (`saveText`).

**Not known until it runs on his phone:** how good the words are with several people in a room (Android's recognizer is made for one person near the phone, English only, and does not say who speaks), whether it keeps up for two hours, how much battery it takes, and whether Xiaomi's Android lets it run that long. The emulator has no recognizer, so CI gives the words by hand.

## 23. The voice level with the door fix (2026-12-26, 0.8.0-beta2)

His words: "If needed update the voice channel in my kanban app too". `VoiceChain` copied again from FlatRaster 0.50.1 (apk-codec2flatraster ec2aa4b, there Codec2 Recorder 2.9.1); `Denoiser`, `Vad`, `Limiter`, `Compressor` were already the same. One change in what it does: the meeting level rises at most 1.5 dB per 40 ms frame (`RISE_CAP_DB`), so a door or a cough right after speech is not lifted up to 19 dB at once and quiet rooms stay quiet between words; measured in Codec2 Recorder (its PLAN.md "Fix for the door"). Two lines added only for that app's test log (`gateG` package-visible, `vadAboveDb()`). `bash tests/run.sh` and `bash tests/dred.sh` pass on the PC. Not tested on a phone.

## 24. A long note leaves out long silences (2026-12-27, planned)

His words: "Do we have voice activated recording in audio only recorder and in kanban", then "Yes add it". No button and no setting: a long note always does it; a short note is unchanged (it stops by itself after 1.5 s of quiet).

**What it does.** The kept sound of a long note leaves out long silences; the words are not touched (the recognizer gets the raw sound as before). Sound counts as present while the voice chain hears a voice (its detector, held 1 s) or its noise gate is open (6 dB above the background, or a voice found by the pitch check, held 300 ms). Everything up to HOLD 3 s after the last sound is kept; after that nothing is coded, but the last BEFORE 1 s is kept aside and coded first when sound comes back, so the start of a word is not cut. A silence longer than 4 s becomes 4 s. The danger, measured in Codec2 Recorder (its PLAN.md, "2.9 test", part 6): its Voice activation with a 1 s hold dropped a third of a far talker's words in a noisy meeting. The long hold and the gate are meant to avoid that; this has to be measured, not assumed.

**Rule set before measuring** (`tests/skip.py`; the app's chain and `Skip` run in Java on 16 kHz sound, 40 ms chunks as on the phone). Inputs: (1) real meetings from the AMI corpus (groups.inf.ed.ac.uk, CC BY 4.0), the table microphone, meetings ES2002a, ES2002b and IS1009a, four pieces of 3 minutes each; a 40 ms chunk has speech when any person's own headset is 10 dB above that headset's quiet (10th percentile); (2) the same pieces with room noise from MS-SNSD added 15 dB below the speech (AirConditioner, CopyMachine, Typing, Restaurant: one per piece in turn); (3) dictation with long pauses: each of 8 English talkers (drowe67/radae `wav/`), its speech cut at its own pauses into pieces with 2 to 20 s of quiet room between them (pink noise 30 dB below the speech), and the same in an office (AirConditioner 15 dB below). Kept if: (a) in every piece of every input, at least 99.5 % of the chunks with speech are kept; (b) in the dictation, the kept time is shorter than the whole (reported). If (a) fails, HOLD 5 s is measured once and kept if it meets (a); if that fails too, long notes stay as they are. The time saved in the meetings is reported only.

**Results (2026-12-27): fails.** HOLD 3 s: speech kept, lowest piece / all: meetings 96.5 / 99.2 %, meetings with noise 96.6 / 99.1 %, dictation 100 / 100 %; time kept: meetings 97 %, dictation 67 % (quiet room) and 60 % (office). HOLD 5 s: meetings 97.8 / 99.5 %, with noise 97.8 / 99.5 %, dictation 100 %; time kept 99 %, 74 % and 68 %. Five and four meeting pieces under 99.5 %. Why: some of what is lost is a headset picking up its own wearer's breath, not heard at the table (-3 dB there), but not all: in ES2002a at minute 6, 13.5 to 14.3 s, a reply 10 to 14 dB above the room in the raw sound left the chain's detector at 2 to 5 dB above its background (after the denoiser) and the pitch check silent, so 1.8 s of a real reply was dropped. As decided, `Skip` with the chain's detector is not used.

**24b. One more detector, rule set before measuring (2026-12-27).** Sound also counts as present when the raw microphone sound of the chunk (before the chain) is 6 dB above the room's quiet, the 10th percentile of the raw chunk levels of the last 30 s. Same inputs, same rule (a) and (b), HOLD 3 s, then 5 s once if (a) fails; if both fail, long notes stay as they are and this is not tried again without the owner's own recordings.

**Results of 24b (2026-12-27).** HOLD 3 s: speech kept, lowest piece / all: meetings 99.96 / 100 %, with noise 99.85 / 99.99 %, dictation 100 / 100 %: (a) passes. Time kept: meetings 100 %, dictation in the office 75 %, in the quiet room 100 %: nothing saved there. Why: the test's pink noise reaches far below 20 Hz, and its chunk levels swing more than 6 dB (9 % of its chunks), so the long hold keeps everything. A phone's VOICE_RECOGNITION source and the chain's own rumble cut (180 Hz) remove that; after a 180 Hz high-pass none of its chunks pass 6 dB. Rule (b) as written ("shorter than the whole") was too weak to catch this.

**24c. The same, the raw level taken after a 180 Hz high-pass (the chain's rumble cut), rule set before measuring (2026-12-27).** Same inputs, rule (a) as before, and (b) made strict: in the dictation the kept time is at most 85 % in both rooms. HOLD 3 s, then 5 s once if (a) fails. If it fails, long notes stay as they are.

**Results of 24c (2026-12-27): fails by a hair.** HOLD 3 s: speech kept, lowest piece / all: meetings 98.99 / 99.77 %, with noise 99.14 / 99.71 %, dictation 100 / 100 %; time kept: meetings 99 %, dictation 67 % (quiet room), 63 % (office). HOLD 5 s: meetings 99.46 / 99.92 %, with noise 99.40 / 99.93 %, dictation 100 / 100 %; time kept: meetings 99 %, dictation 74 % and 72 %: (a) fails in one piece of each meeting input (15 and 16 chunks of 40 ms, 0.6 s in 3 minutes); (b) passes. What those chunks are, looked at after the result: all four headsets rising together by 9 to 17 dB (a sound in the room, below 180 Hz at the table: a knock or a chair, not one person's voice), or one headset 11 to 14 dB up while the table microphone is 2 dB over its quiet (the wearer's breath or murmur, not heard in the room). So, as far as this test can tell, no audible speech is lost; but the rule says 99.5 % and the result is 99.4 %, so by the rule a long note stays as it is. **Waiting for the owner**: add it anyway (HOLD 5 s, a silence over 6 s becomes 6 s, about a quarter of a dictation's length saved, almost nothing in a meeting), or leave it. `Skip.java` is kept in `tests/` with `SK.java` and `skip.py`.

**Decision (2026-12-27):** the owner, shown the result and the reasons: "Yes". In the app from 0.8.0-beta3: `Skip` (HOLD 5 s, BEFORE 1 s, sound = the chain's voice, its gate open, or the level above 180 Hz 6 dB over the 10th percentile of the last 30 s) in `Voice.record` for long notes only; short notes unchanged; the recognizer still gets every chunk. `tests/T10.java` checks Skip (8 checks); `tests/skip.py` gives the numbers above from the app's own class. Not tested on a phone.

**A flaw found by the emulator test (2026-12-27, before any release):** parts were cut by the length of sound coded, so with silences left out one part could span an hour and a flat battery could lose far more than 15 minutes. Parts are cut by the time heard again (`heard` in `Voice.record`); a part's stored length is the sound kept. The smoke test counted parts of 8 s or more; with the emulator's silent microphone a part now keeps about 6 s, so it counts parts of 1 s or more (still at least 2 in 30 s).

## 25. Save and clear, and a tighter look (2027-01-01, 0.8.0-beta10)

His words: "I need to manage done somehow. Bulk remove but first save them to MD? ... Also redesign UI. Too much padding I guess."

**Save and clear.** One button at the foot of a column with the role done, in place of its add field (nothing is added to Finished by hand). It asks once: Older than a week (the blue button, when there are some and they are not all), All, Cancel. `Db.clearFinished`: one transaction that picks (`Clear.pick`), writes the file, reads it back, and only then archives; if the file fails, nothing changes. One Undo. No setting, no schedule, no new screen, no schema change.
- *Cleared = archived, not deleted:* the statistics and the weekly review are computed from those rows, and a backup carries them with their recordings. So the database does not shrink; if recordings ever make it too big, that is a separate decision.
- *A card with steps goes as a whole.* A finished step of an open card stays, or "2/5" on that card would change. So does a card with a focus that runs or whose time waits for a correction.
- *The file:* `2027-01-01 Finished cards.md` beside the long notes, a section per day, the same lines under a card as the board's Markdown export. A new file each time; the old ones are never touched. Before Android 10 it is in the app's own folder (`Android/data/pl.littlekanban/files/Documents`).

**The look.** Measured cause: page, column and card padding added up to 38 px before a title, a one-line card took 64 px with its text at the top, and the card panel's fields had a margin twice. Now a column is one list of rows (49 px for one line) with a thin line between them; titles start at one edge, the family badge moved beside the handle; 12 px is the one side margin of Doing, sheets and cards, 8 px the one gap. The card's title is a heading with a line under it, not a box. Unchanged on purpose: 16 px text, 7:1 contrast, 48 px targets, colours, one blue button, every gesture.
