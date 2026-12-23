# Speech to text on Android: what Little Kanban uses and the traps

Written 2026-12-23 for voice notes (PLAN.md section 15). Facts from the Android API reference and the Android 16 framework classes (Robolectric `android-all` 16, compiled against); **nothing here was measured on a phone yet**. The phone results go in section "Measured" below.

## The calls

| what | call | Android |
|---|---|---|
| any recognizer at all | `SpeechRecognizer.isRecognitionAvailable(ctx)` | all |
| on-device recognizer | `isOnDeviceRecognitionAvailable(ctx)`, `createOnDeviceSpeechRecognizer(ctx)` | 12 (API 31) |
| feed our own sound | `RecognizerIntent.EXTRA_AUDIO_SOURCE` (a `ParcelFileDescriptor`, the read end of `createPipe()`), with `EXTRA_AUDIO_SOURCE_CHANNEL_COUNT` 1, `EXTRA_AUDIO_SOURCE_ENCODING` `AudioFormat.ENCODING_PCM_16BIT`, `EXTRA_AUDIO_SOURCE_SAMPLING_RATE` 16000 | 13 (API 33) |
| which languages, installed or downloadable | `checkRecognitionSupport(intent, executor, RecognitionSupportCallback)` → `RecognitionSupport.getInstalledOnDeviceLanguages / getPendingOnDeviceLanguages / getSupportedOnDeviceLanguages / getOnlineLanguages` | 13 |
| download a language for offline use | `triggerModelDownload(intent with EXTRA_LANGUAGE)` | 13 |
| Polish or English by itself | `EXTRA_ENABLE_LANGUAGE_DETECTION` true + `EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES`; `EXTRA_ENABLE_LANGUAGE_SWITCH` (`LANGUAGE_SWITCH_BALANCED`) + `EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES`; the answer in `RecognitionListener.onLanguageDetection(Bundle)`: `SpeechRecognizer.DETECTED_LANGUAGE`, `LANGUAGE_DETECTION_CONFIDENCE_LEVEL` | 14 (API 34) |
| the system's own voice screen | `startActivityForResult(new Intent(ACTION_RECOGNIZE_SPEECH))`, text in `RecognizerIntent.EXTRA_RESULTS` | all; needs no permission |

## Traps

- **Android 11+ hides the recognizer from the app** unless the manifest has `<queries>` with the intent `android.speech.RecognitionService` (and `android.speech.action.RECOGNIZE_SPEECH` for the system voice screen, not used); without it `isRecognitionAvailable` says false.
- Every `SpeechRecognizer` call must be made on the main thread; `destroy()` each one after its answer.
- Through a pipe the recognizer has no microphone of its own: the end of the sound is the closing of the pipe (the 0.6.0-beta2 Voice test sent a clip at twice real time, then 1.5 s of silence, then closed it).
- `createSpeechRecognizer` (the "default" recognizer) may send sound to its maker's servers; the app itself has no internet permission. `EXTRA_PREFER_OFFLINE` asks for offline but does not promise it.
- Little Kanban's minSdk is 26: every call above sits behind a `Build.VERSION.SDK_INT` check. `RecognitionListener.onLanguageDetection` is a default method, so overriding it is harmless below 34.
- No Android SDK in the cloud session: `javac --release 11 -classpath android-all-16-robolectric-13921718-2.jar` (Maven Central, 203 MB) compiles the app's Java the same way `build.sh` does, before CI.

## What voice notes use (0.6.0-beta3)

- One recognizer per note, `EXTRA_AUDIO_SOURCE` = the read end of a pipe, written with the raw microphone sound as it is recorded; `EXTRA_SEGMENTED_SESSION` = `EXTRA_AUDIO_SOURCE` asks for one session that lasts until the pipe is closed, with words in `onSegmentResults` and the end in `onEndOfSegmentedSession`. A recognizer that ignores it answers with `onResults`; both are handled. If it stops listening early, writes to the pipe fail and are ignored; the sound is still kept.
- The pipe is closed when the recording ends; the words are awaited at most 8 s.
- `ERROR_LANGUAGE_UNAVAILABLE` / `ERROR_LANGUAGE_NOT_SUPPORTED` on the on-device recognizer: `triggerModelDownload(en-US)` once, and the note says English is being downloaded.

## Measured

Nothing yet. He chose to skip the Voice test (2026-12-23); the first voice notes on his phone will tell. The emulator in CI (Android 14, x86_64) has no recognizer at all (`isRecognitionAvailable` false); recording from its microphone works.
