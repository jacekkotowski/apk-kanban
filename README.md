# Little Kanban

A small, calm, offline Kanban for one person on Android. It opens on what you are **doing now**, not on everything you have not done. No account, no internet permission, no ads, no libraries. Permissions: notifications and an exact alarm (so that the end of a focus rings on time), the microphone (asked at your first voice note) and, only if you switch it on, reading your calendar's event times.

<p>
<img src="docs/screenshots/doing.png" width="200" alt="Doing: one large card with its first step and Start 20 min, the others as slim rows with their deadlines">
<img src="docs/screenshots/focus-dark.png" width="200" alt="A focus runs: only its card, the time left in large digits, Pause, Stop and Finish, dark theme">
<img src="docs/screenshots/split.png" width="200" alt="Splitting a card into small steps">
<img src="docs/screenshots/statistics-dark.png" width="200" alt="Statistics for the week, dark theme">
</p>

<sub>The app's own screens (0.7) with sample cards, drawn in a desktop browser.</sub>

## Try it

1. On your Android phone (Android 8 or newer) download **[LittleKanban.apk — v0.7.0](https://github.com/jacekkotowski/apk-kanban/releases/download/v0.7.0/LittleKanban.apk)**, the [latest stable release](https://github.com/jacekkotowski/apk-kanban/releases/latest). 4.2 MB; 🎤 needs a 64-bit phone.
2. Open the file. Android asks to allow installing from your browser or file app: allow it for this install. Play Protect may say it does not know the app; choose *Install anyway* (the app is not on Google Play).
3. Open **Little Kanban**, tap **＋ To-do**, write one thing, tap **Start 20 min now**.

Later versions install over this one and keep your board (same signing key). All versions: [Releases](https://github.com/jacekkotowski/apk-kanban/releases).

## What it does

- **Doing first:** the first card is large, with its next small step and one **Start 20 min** button; the others are slim rows. (10, 50 minutes and a stopwatch are in the card, under More.)
- **One card while you work (0.7):** during a focus the screen shows only that card, the time left in large digits, and Pause, Stop, Finish. At the end: **20 min more**, **Break 5 min** (it rings too), Finish, or back to Doing; "What did you do?" is optional.
- **Four columns by role:** Later, Waiting, Doing, Finished. Rename, reorder, add more.
- **Move cards** by swipe (a swipe means something by column: right finishes a Doing card, left sends it to Later, a long swipe left sends it to Waiting; a word shows behind the card and a short tick marks the threshold; the Doing screen swipes too, and there a held card can be dragged up or down, or ↓ beside Start puts the first card second), by holding and dragging (the board pans slowly when you move towards the edge and faster in the last strip, with a tick for each column), or by buttons. Every change has an **Undo** for eight seconds.
- **Waiting** asks quietly what the card waits on, and offers **Split into steps** to split off a step you can do now. **Split** a big card into steps; steps share a colour and the parent shows "2/5".
- **Deadline (0.7), optional:** Today, Tomorrow or Pick a day, or just write or say it: "Pay the gas bill by Friday". From the day before, the card shows on Doing, right after the first one. No alarm.
- **Honest focus time:** only real time is logged; stopping early is fine. The end rings on time, also when the phone is locked (an exact alarm since 0.7).
- **Statistics** behind the menu: focus time, finished, typical time to finish. No scores, no streaks.
- **Save & clear (0.8):** at the foot of Finished: the finished cards go into one Markdown file in `Documents/Little Kanban`, then off the board; older than a week, or all. Statistics and backups keep them.
- **Backup, restore and export** (JSON, Markdown, CSV) to a place you choose; the backup includes voice notes. The app has no internet permission; for the words of a voice note it asks the phone's own speech recognizer, which works on the phone when it can (on-device), else it is the phone's speech service.
- **Quick capture:** **＋ To-do** at the bottom of Doing, or + on the widget: write it, then Save to the top of Later or **Start 20 min now**; **🎤 Say it**, or 🎤 on the widget, records a short note in English: your words become the card (on the phone, Android 13 or newer), the recording is kept in the card and in the backup; 🎤 beside the note of any card adds to that card (DRED, about 10 KB a minute; 64-bit phones); the round share button of a card sends its title and note to another app, and the one beside a recording sends the sound as an .m4a file that any phone or computer plays; Share text from any app to Little Kanban and it lands at the top of Later; press and hold the app icon for **Add to Later**; **Note a thought** during a focus saves a distraction without stopping the timer.
- **Calendar, optional:** **Plan in calendar** (card, More) opens your calendar app with the card filled in. A menu switch, off by default, shows how long you are free (event times only, never titles). Still no internet.
- **Weekly review** (menu): about 10 minutes, four pages: what you finished, what is waiting, what to keep in Doing and three things for next week, and cards nobody touched for 30 days. A quiet line on your review day, no notification.
- **Home-screen widget (0.5.0):** your first card in Doing with its first step and a **Start** button (20 minutes); while a focus runs, its clock and **Stop**. Two rows high, its buttons say **+ To-do**, **🎤 Say it** and **Start 20 min**. For a long speech or a conversation tap 🎤 (here or in the app), then **Long note** (0.8): it goes on with the phone locked, for at most 3 hours, and writes the words into one card and into an .md file in `Documents/Little Kanban`. Add it: press and hold the home screen, Widgets, Little Kanban. The clock is drawn by Android, so it costs no battery.
- **Notes in Markdown (0.5):** paste or type a note; a longer note folds with its triangle, lines starting with # are sections that fold, - and 1. make lists; **Edit** changes it. A long text pasted, typed or dictated into an add field gives a title (its beginning) and a note (the whole text).
- Easy to read: 16 px or more and a contrast of 7:1 or more for what you read and tap, in the light and the dark theme. Pinch for card size; follows the phone's font size; screen-reader labels; a button for every gesture.

## Help test it

Before 0.7.0 its author tried four things on one phone, and they work: sharing a recording, sharing a card, a long note, and the bell with the phone locked. It has not been tried widely. Especially useful to hear:
- Does the swipe feel right: does a flick move a card when you mean it and never when you scroll? Is the word behind the card clear?
- Is the small haptic tick noticeable but not annoying?
- Does one-tap Start feel right? Does the end of a focus ring on time with the phone locked? Is the question "What did you do?" welcome or a nuisance?
- When a card goes to Waiting, is "Split into steps" useful or in the way?
- Does the drag across columns feel controllable (the slow and fast pan, the tick for each column)? Do the pans by finger in the gutters and headers also feel too fast?
- Does sharing to Little Kanban work from your browser and from Gmail (title, link in the note)?
- Does Plan in calendar open your calendar app with the card filled in?
- With "Show free time from my calendar" on and a real calendar: is "Free until" right with declined, all-day and overlapping events?
- Weekly review: do the counts match your week, and is ten minutes pleasant or too long?
- Does the "Focus finished" notification come when the phone is locked? Do backup and restore work?

New in 0.5 and not yet tried on a phone: **notes in Markdown** and the **home-screen widget**. Share or paste a long text into a card, fold and unfold the note, and edit it with the keyboard open; try a large font and TalkBack.

For the widget: add it (press and hold the home screen, Widgets, Little Kanban), Start a focus from it, lock the phone, look at the clock, Stop from the widget and answer "What did you do?" in the app. Try dark mode and a large font too. Placing the widget and tapping its buttons has not been tested automatically or on a phone yet.

Report anything at **[Issues](https://github.com/jacekkotowski/apk-kanban/issues)** (phone model and Android version help).

## Build

Needs the Android SDK (platform 36, build-tools 36.0.0), the Android NDK (`ANDROID_NDK_ROOT`, for DRED) and a `signing.env` next to `build.sh` (`KS_FILE=…`, `KS_PASS=…`). Then `ANDROID_SDK_ROOT=/path/to/sdk bash build.sh`. Tests: `bash tests/run.sh`; DRED on the PC: `bash tests/dred.sh` (gcc, JDK). GitHub Actions tests, builds, runs an emulator test with an upgrade from the previous release, and publishes a release for every `v*` tag, or from a manual run on main with "release" ticked (it then tags the version in the manifest). Plan, decisions and known limits: `PLAN.md`.

## Third-party code

One library, for voice notes: **Opus 1.6.1** with DRED (`third_party/opus-1.6.1`, unchanged; BSD licence in `COPYING-opus`), built into `libdred.so` with the flags in `opusflags.sh`, as in FlatRaster and Codec2 Recorder. The JNI file `jni/dredjni.c` and the voice chain (`Denoiser`, `VoiceChain`, `Vad`, `Limiter`, `Compressor`, `DredLib`) are copied from FlatRaster (`apk-codec2flatraster`).
