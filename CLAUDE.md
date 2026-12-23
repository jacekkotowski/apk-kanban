# Little Kanban

Small offline personal Kanban for Android. Hand-built APK, no Gradle: aapt2, javac, d8, zipalign, apksigner (`build.sh`). WebView UI in `app/assets/index.html` (vanilla JS/CSS), a small `@JavascriptInterface` bridge in `MainActivity`, SQLite in `Db.java`. Package `pl.littlekanban`. Interface text is English. Built on the pattern of `jacekkotowski/apk-news-reader` (Stash Reader); leave that repo untouched.

**Lean above all (Jacek, 2026-12-19).** A Kanban board and a focus timer for one person, almost finished. It must organize his life without growing. An addition is made only when it closes a gap found in use on the phone, and it should replace or simplify something where it can. No new screens, settings, permissions or columns in the database unless there is no other way; no streaks, scores, reminders, tags, due dates, sync or accounts. When in doubt, leave it out and say so in one line.

- Plan, decisions, research, phases: `PLAN.md`. One phase at a time; each ends with green CI for the exact commit and a GitHub pre-release.
- No third-party libraries, no network permission, no account, no analytics, no AI API in the APK. One exception (Jacek, 2026-12-23): Opus 1.6.1 with DRED for voice notes (`third_party/opus-1.6.1`, unchanged; `libdred.so` for arm64-v8a and x86_64, built by `build.sh` with the NDK). Its JNI file and the voice chain are copied from FlatRaster; keep them the same as there (each file says where from).
- Voice notes (PLAN.md 15): `Voice` records 16 kHz, raw sound through a pipe to Android's recognizer in English (Android 13+), clean sound (FlatRaster chain) to DRED q4; the stream is base64 text in `voice_notes.audio` (schema 5), so the backup carries it. `VoiceActivity` is the widget's 🎤. Facts and traps: `docs/speech.md`. DRED on the PC: `bash tests/dred.sh`.
- Core classes (listed in `tests/core.txt`) have no Android imports so `bash tests/run.sh` tests them on a PC. Test names are sentences. JS logic that matters (gesture state machine) is tested by `node tests/*.js`.
- minSdk 26, Java 11 source level: avoid `List.of`, `Map.of`, `String.isBlank`, `strip`, `repeat`.
- Behaviour and statistics read a column's `role` (backlog/active/blocked/done/custom), never its name.
- Schema changes are additive: raise `Db.VERSION`, add one block in `onUpgrade`, test upgrade from the previous release. Every card change writes a `card_events` row in the same transaction.
- Time logs are never invented: a session's time comes from stored timestamps; when recovery is unsure the session is marked `uncertain` and the user corrects it (audit row in `session_corrections`).
- Never commit `*.keystore` or `signing.env`; never print a password. The key is in the private repo `apk-signing-keys/apk-kanban/`. CI refuses a release whose APK is not signed with the release key (SHA-256 19:C5:51:AE:…:E9:44). Releases come from a `v*` tag or from a manual run on main with "release" ticked (`gh api -X POST repos/jacekkotowski/apk-kanban/actions/workflows/android.yml/dispatches -f ref=main -f 'inputs[release]=true'`), which tags the manifest's version itself.
- Raise `versionCode`, `versionName` (manifest) and `MainActivity.VERSION` with every release; rewrite `release-notes.md`.
- Don't call anything working unless the CI run for that exact commit is green. State plainly what was not tested on a phone.
- Every gesture has a tap alternative in the card sheet (WCAG 2.5.1 / 2.5.7). Touch targets at least 48 px.
- Plain English in docs and commit messages.
- The WebView text zoom is the pinch density times the phone's font scale (`Pinch.effective`, 70 to 250 %); the page gets the density (`setDensity`) when the fingers are up. Cards show less at 90 % or less and more at 130 % or more (`Gesture.Dens`).
- Accessibility rules: every control has an accessible name; board and Doing cards read "#1, title, in Doing, 2 of 5 steps finished"; sheets take focus, trap it (the page behind is `inert`) and give it back; notes and timer changes go to the polite live region `#live`; `prefers-reduced-motion` turns transitions off. CSV text cells that start with = + - @ get a leading apostrophe (`Export.safe`).
