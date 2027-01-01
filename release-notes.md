Little Kanban 0.8.0-beta10 (pre-release): empty Finished in two taps, and a tighter look. Install over any earlier version and your board is kept.

**New in beta10**
- **Save & clear.** At the foot of Finished on the board. It writes the finished cards into one Markdown file in **Documents/Little Kanban** (title, note, first step, deadline and focus log, by the day they were finished) and only then takes them off the board. Choose **Older than a week** or **All**. Undo brings them back for eight seconds. Statistics, the weekly review and backups keep them. Recordings are not in the file; a backup has them. A finished step stays until its whole card is finished.
- **More cards, less empty space.** A column is now one list with thin lines instead of boxes inside a box: about a third more cards fit, and every title starts at the same edge. Doing, the card and the menu lost their spare padding. Text and buttons are as large as before.
- Finished has no "Add a card" field any more; Save & clear is in its place.

Not tried on a phone.

**From beta9**
- **TinyASR writes the words of voice notes** in place of Whisper: on the phone, offline, Polish or English, its models inside the app (the app is about 75 MB), so it works at once with no download. On Polish sentences it got 4 % of words wrong against Whisper small's 20 %, about 90 times faster (measured on a computer). Whisper's downloaded model (190 MB) is removed from the phone, and the app no longer has the internet permission. Not run on a phone.

**From beta8**
- **Voice task widget**: an orange button with a task card and a plus. Long-press the home screen, Widgets, Little Kanban, **Voice task**. One tap starts recording: your first words become the task's title, the rest of what you say its notes. Pauses to think are fine: it stops after 4 seconds of silence or on Stop, at most 5 minutes. "Eee", "okay", "add a task" at the start are left out; "by Friday" sets the deadline; the recording stays in the card. A widget from beta7 changes by itself. Not run on a phone.

**From beta5**
- **A long meeting can't run Whisper out of memory.** When Whisper falls behind, the sound still waiting goes to the phone's storage instead of memory: about 115 MB per hour of backlog. A long note's window stays until Whisper has written the last words. Not run on a phone.

**From beta4**
- **Whisper writes the words of voice notes**, on the phone, offline, Polish or English. Its model (190 MB) downloads by itself once, on Wi-Fi only; until then the phone's recognizer writes them as before. For this alone the app now has the internet permission. Not run on a phone.

**From beta3**
- **A long note leaves out long silences.** Any silence over 6 seconds is kept as 6 seconds, so a dictation with pauses takes about a quarter less; a meeting hardly changes, people are rarely quiet that long. The words are not affected: the recognizer still hears everything. A recording's length is the length kept. Measured on a computer in real meetings: 99.4 % or more of the speech kept in every piece (the rest looked like knocks and breathing); not tried on a phone.

**From beta2**
- **Recordings: a door or a cough just after you speak is no longer made loud, and a quiet room stays quiet between words.** The automatic level now rises at most 1.5 dB every 40 ms. The same voice code as Codec2 Recorder 2.9.1 and FlatRaster 0.50.1; measured on a computer in simulated rooms and real meetings, not on a phone.

**From beta1**

**New**
- **Long note, up to 3 hours.** Tap **Say it** (or 🎤 on the widget or in a card), then **Long note**. Lock the phone or use other apps: it goes on until **Stop**, in its window or in the notification.
- **Written while you talk.** The words go into one card, under a heading for every 15 minutes. The window shows the last words heard.
- **An .md file.** The whole text is also in the phone's folder **Documents/Little Kanban** (Android 10 or newer).
- **Saved as it goes.** Every 15 minutes the sound is kept in the card as a recording of its own, so a flat battery costs little.

**Good to know**
- The words come from the phone's own recognizer: English, Android 13 or newer, made for one person near the phone. In a meeting expect gaps, and it does not say who speaks. If the phone has no on-device recognizer, it may use the internet.
- Tell the others that you record.
- Three new permissions, given at install without a question: Android demands them for listening while the phone is locked.

**Please try, the short one first**
1. Five minutes with the phone locked. Are the words in the card and in the .md file?
2. Then a real hour. Is all the sound there, are there gaps in the words, how much battery did it take?
3. On a Xiaomi first: App info, **Autostart** on, **Battery saver** to **No restrictions**.

**Not tested on a phone.** The emulator has no speech recognizer; there the words were given by hand.
