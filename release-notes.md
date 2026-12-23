Little Kanban 0.6.0-beta3 (pre-release): voice notes. Everything from 0.6.0-beta1 is kept; the Voice test of beta2 is gone. Install over it and your board is kept.

**New: say a to-do**
- **In the app:** tap **+** at the top of Doing, then **🎤 Record**, and say your to-do in English. It stops by itself after a short pause (or tap **■ Stop**; at most one minute). It goes straight to the top of Later.
- **On the widget:** tap **🎤**. A small window listens and saves to Later without opening the app. **Cancel** throws it away.
- **Your words become the card:** the beginning is the title, a long note keeps the whole text (as with paste). If the phone gave no words, the card is called "Voice note 14:05" and the message says why.
- **The recording is kept** in the card: open it, **▶ 0:18 · 23 Dec 14:05** plays it, **Delete** removes it (the words stay). It is cleaned with FlatRaster's voice path (noise removed, level evened) and squeezed with DRED: about 10 KB a minute.
- **In the backup:** voice notes are in the backup file and come back with a restore.

**Words, honestly:** the words come from Android's own speech recognizer, in English for now. On Android 13 or newer the app gives it the recording as you speak. If the phone has an on-device recognizer, nothing leaves the phone; if English is not downloaded yet, the app asks the phone to download it and the next notes get words. Without an on-device recognizer the phone's speech service is used, which may use the internet. The app itself still has no internet permission.

**Please try on the phone**
1. + then 🎤 Record, say "Pay the gas bill by Friday", wait. Is the card at the top of Later with those words?
2. Say something longer (two sentences). Is the beginning the title and the whole text in the note?
3. Open the card and play it. Is the voice clear?
4. The widget's 🎤 (the widget may need a change on your board to show the new button).
5. If a card says "no words": what did the message say?

**Not tested on a phone.** Tested automatically: the voice chain and DRED on a PC (coding and playing back a voice-like sound: 5 s = 703 bytes), the note's format, the stop rule and the backup (18 checks), the page in a desktop browser (light and dark), and in an Android emulator: a 3-second note from the emulator's silent microphone becomes "Voice note HH:MM" in Later and plays back. The emulator has no speech recognizer, so the words were not tested, nor the widget's 🎤. The APK grows from 150 KB to a few MB (DRED for 64-bit phones). 32-bit phones get no 🎤.
