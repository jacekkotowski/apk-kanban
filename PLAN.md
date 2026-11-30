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

- One row per session in `work_sessions`; at most one `active`/`paused` row (unique partial index). Every start/pause/resume/stop is one transaction.
- Stored: `started_wall`, `run_since_wall` (wall time of the current running stretch), `run_since_elapsed` + `boot_id` (elapsedRealtime and a boot marker, added in schema v2), `active_s` (seconds before the current stretch), `planned_s`.
- Running time = `active_s` + (now − run start). In the same boot it uses `elapsedRealtime` (immune to clock changes). After reboot or process death it uses wall time, capped at `planned_s` for countdowns; if the wall clock went backwards, or an open stopwatch has run more than 3 h unattended, the session becomes `uncertain` and the app asks for the real time (old value kept in `session_corrections`).
- End of countdown: an inexact `setAndAllowWhileIdle` alarm posts a notification; the logged end is `start + planned`, never the moment the alarm fired. Alarm lost at reboot → handled at next launch. Optional ongoing notification with a count-down chronometer. `POST_NOTIFICATIONS` asked when the first focus session starts.
- Tests (core, no Android): process death mid-session, clock forward/back, reboot, midnight crossing, pause/resume, duplicate stop, stop after target.

## 6. Data model

Schema v1 (in `Db.onCreate`): `boards`, `columns(role, ord, wip_limit)`, `families(colour, name)`, `cards(column_id, rank, parent_id, family_id, title, note, created, started, done, archived)`, `card_events(type, from/to column, from/to rank, info)`, `work_sessions`, `session_corrections`, `prefs`. Later versions only add columns/tables. Backup = one JSON file of all tables (lossless, restorable); Markdown and CSV exports via the share sheet.

## 7. Statistics (phase 5)

Period: Today / Week / Month / All, in the phone's time zone; a period is [local midnight of the first day, local midnight after the last day). Snapshot numbers (WIP, blocked now, age) are labelled "now"; period numbers are clipped to the period. Focus time = sum of active intervals intersecting the period. Completed = unique leaf cards whose latest entry to `done` is in the period; a reopened card counts once, at its last completion. Parent cards are never counted as completed actions or WIP. Family progress = done leaves / all leaves. Missing history shows "—", never a guess. Fixtures for every rule.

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
