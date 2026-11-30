# Little Kanban

A small, calm, offline Kanban for one person on Android. No account, no internet permission, no libraries.

**What it does**
- Opens on **Doing**: up to three cards, the first one large. Tap Start, pick 10, 25 or 50 minutes or a stopwatch.
- Four columns by role: Later, Doing, Waiting, Finished. You can rename, reorder and add columns.
- Move cards by swipe, drag or buttons (Previous / Next column, Up, Down, Move to...). Every change has a 4 second Undo.
- Split a big card into steps; steps share a family colour and the parent shows its next step.
- A focus timer that logs real time only; a session the app is not sure about is yours to keep or correct.
- Statistics behind the menu: focus time, finished, typical time to finish, by family. No scores, no streaks.
- Backup and restore (JSON), the board as Markdown, sessions and events as CSV. Files go where you choose.
- Pinch to change card density; follows the phone's font size, dark theme, screen readers and reduced motion.

**Download** the latest APK from [Releases](../../releases). Pre-releases are work in progress.

**Build** (needs the Android SDK, platform 36, build-tools 36.0.0, and a `signing.env` next to `build.sh`):

```
KS_FILE=kanban.keystore
KS_PASS=...
```

Then `ANDROID_SDK_ROOT=/path/to/sdk bash build.sh`. Tests: `bash tests/run.sh`. GitHub Actions tests, builds, runs an emulator test (with an upgrade from the previous release) and publishes a release for every `v*` tag.
Plan, decisions and known limits: `PLAN.md`.
