Little Kanban 0.6.0-beta2 (pre-release): a voice test before voice notes are built. Everything from 0.6.0-beta1 is unchanged; install over it and your board is kept.

**Please do this once (2 minutes)**
1. Menu (⋮), **Voice test**.
2. Tap **Record 5 s** and say one sentence in **Polish**, for example a to-do. Allow the microphone when asked. Wait until the list stops growing (up to a minute).
3. Tap **Record 5 s** again and say one sentence in **English**.
4. If you like, tap **System screen: Polish** and say the sentence again.
5. Tap **Copy report** and paste it to me.

The test records 5 s with the app's own microphone path (FlatRaster's voice chain: denoise, gate, automatic level), then asks Android's speech recognizer to write down what you said, in Polish, in English, and "auto" (Polish or English by itself), from the raw and the cleaned recording. **Play raw** and **Play cleaned** let you hear both. If the report says Polish is not installed, tap **Get Polish and English offline**, wait a few minutes, and try again.

The report decides how voice notes are built: whether the phone can turn your speech into text on the phone, in both languages, while the app keeps the clean recording. The Voice test goes away again when voice notes come.

**Privacy.** The app has no internet permission and sends nothing. Lines marked **on-device** stay on the phone. Lines marked **default** use the phone's own speech service (usually Google's), which may use the internet.

**New permission:** the microphone, asked only when you tap Record 5 s.

**Not tested on a phone.** Tested automatically: the voice chain on synthetic sound (11 checks on a PC), the Voice test sheet in a desktop browser, and in an Android emulator (records from the emulator's microphone without crashing). Whether recognition works at all can only be seen on your phone.
