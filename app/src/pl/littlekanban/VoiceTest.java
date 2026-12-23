package pl.littlekanban;

import android.app.Activity;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 0 of voice notes (PLAN.md section 15), temporary: measures on his phone what Android's speech recognizer does with his Polish and
 * English, fed the app's own recording through a pipe (EXTRA_AUDIO_SOURCE, Android 13+), raw and through FlatRaster's voice chain.
 * Everything it finds is a line of plain text in the report, which the page shows and he can copy. Removed again in phase J.
 * All recognizer calls are on the main thread, as Android asks.
 */
final class VoiceTest {
    interface Out { void report(String text, boolean busy); }

    static final int SECONDS = 5, FS = VoiceClip.FS, TIMEOUT_MS = 20000;
    private final Activity a; private final Out out; private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> lines = new ArrayList<>();
    private volatile boolean busy;
    private short[] raw, clean;
    private MediaPlayer player;
    private long sysStart;

    VoiceTest(Activity a, Out out) { this.a = a; this.out = out; }

    private void say(String s) { android.util.Log.i("kanban-voice", s); main.post(() -> { lines.add(s); show(); }); }
    private void show() { out.report(android.text.TextUtils.join("\n", lines), busy); }
    void note(String s) { say(s); }
    private void done() { main.post(() -> { busy = false; show(); }); }

    /** What the phone offers, before any recording. */
    void info() {
        lines.clear();
        lines.add("Little Kanban " + MainActivity.VERSION + " voice test, " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        lines.add("Recognizer available: " + SpeechRecognizer.isRecognitionAvailable(a));
        boolean dev = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(a);
        lines.add("On-device recognizer: " + (Build.VERSION.SDK_INT < 31 ? "needs Android 12" : dev));
        lines.add("Feeding our own recording (pipe): " + (Build.VERSION.SDK_INT >= 33 ? "Android allows it" : "needs Android 13"));
        lines.add("Detecting Polish or English by itself: " + (Build.VERSION.SDK_INT >= 34 ? "Android allows it" : "needs Android 14"));
        for (String l : lines) android.util.Log.i("kanban-voice", l);
        show();
        if (dev && Build.VERSION.SDK_INT >= 33) support(true);
        else if (SpeechRecognizer.isRecognitionAvailable(a) && Build.VERSION.SDK_INT >= 33) support(false);
    }

    private SpeechRecognizer make(boolean onDevice) {
        return onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(a) : SpeechRecognizer.createSpeechRecognizer(a);
    }

    /** Which of Polish and English the recognizer has installed, can download, or only online (Android 13+). */
    private void support(boolean onDevice) {
        try {
            SpeechRecognizer r = make(onDevice);
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            r.checkRecognitionSupport(i, a.getMainExecutor(), new RecognitionSupportCallback() {
                @Override public void onSupportResult(RecognitionSupport s) {
                    String w = onDevice ? "On-device" : "Default recognizer";
                    lines.add(w + " installed: " + plEn(s.getInstalledOnDeviceLanguages()) + "; downloading: " + plEn(s.getPendingOnDeviceLanguages())
                            + "; can download: " + plEn(s.getSupportedOnDeviceLanguages()) + "; online: " + plEn(s.getOnlineLanguages()));
                    android.util.Log.i("kanban-voice", lines.get(lines.size() - 1)); show(); r.destroy();
                }
                @Override public void onError(int e) { lines.add("Language check: " + err(e)); android.util.Log.i("kanban-voice", lines.get(lines.size() - 1)); show(); r.destroy(); }
            });
        } catch (Throwable t) { lines.add("Language check failed: " + t); show(); }
    }

    private static String plEn(List<String> l) {
        if (l == null || l.isEmpty()) return "none";
        List<String> k = new ArrayList<>();
        for (String s : l) if (s.toLowerCase(java.util.Locale.ROOT).startsWith("pl") || s.toLowerCase(java.util.Locale.ROOT).startsWith("en")) k.add(s);
        return (k.isEmpty() ? "no Polish or English" : android.text.TextUtils.join(", ", k)) + " (" + l.size() + " in all)";
    }

    /** Asks the on-device recognizer to download Polish and English for offline use (Android 13+). */
    void download() {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(a)) { say("Download: needs Android 13 and an on-device recognizer"); return; }
        for (String lang : new String[]{"pl-PL", "en-US"}) {
            try {
                SpeechRecognizer r = make(true);
                r.triggerModelDownload(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang));
                say("Download of " + lang + " asked for; open the test again later to see it installed");
                main.postDelayed(r::destroy, 5000);
            } catch (Throwable t) { say("Download of " + lang + " failed: " + t); }
        }
    }

    /** Records SECONDS seconds (the microphone permission is already granted), then runs every recognizer test one after another. */
    void record() {
        if (busy) return;
        busy = true; say("Recording " + SECONDS + " s: say one sentence now (Polish, or English)…");
        new Thread(() -> {
            AudioRecord rec = null;
            try {
                int min = AudioRecord.getMinBufferSize(FS, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, FS, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, VoiceClip.CHUNK * 8));
                if (rec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("the microphone did not open");
                short[] s = new short[SECONDS * FS];
                rec.startRecording();
                int got = 0;
                while (got < s.length) { int n = rec.read(s, got, Math.min(VoiceClip.CHUNK, s.length - got)); if (n <= 0) throw new IllegalStateException("read gave " + n); got += n; }
                raw = s;
                long t0 = SystemClock.elapsedRealtime();
                clean = VoiceClip.clean(s);
                long chainMs = SystemClock.elapsedRealtime() - t0;
                File dir = new File(a.getFilesDir(), "voicetest"); dir.mkdirs();
                try (FileOutputStream f = new FileOutputStream(new File(dir, "raw.wav"))) { f.write(VoiceClip.wav(raw, FS)); }
                try (FileOutputStream f = new FileOutputStream(new File(dir, "clean.wav"))) { f.write(VoiceClip.wav(clean, FS)); }
                say("Recorded: raw peak " + VoiceClip.peakDb(raw) + " dBFS, RMS " + VoiceClip.rmsDb(raw) + "; after the voice chain peak " + VoiceClip.peakDb(clean)
                        + ", RMS " + VoiceClip.rmsDb(clean) + "; the chain took " + chainMs + " ms for " + SECONDS + " s");
                main.post(this::runAll);
            } catch (Throwable t) { say("Recording failed: " + t); done(); }
            finally { if (rec != null) { try { rec.stop(); } catch (Throwable ignored) {} rec.release(); } }
        }, "voicetest").start();
    }

    private static final class Job { final String sound, lang; final boolean onDevice; Job(String s, String l, boolean d) { sound = s; lang = l; onDevice = d; } }
    private final List<Job> jobs = new ArrayList<>();

    private void runAll() {
        jobs.clear();
        if (Build.VERSION.SDK_INT < 33) { say("Pipe tests skipped: they need Android 13. Try the system voice screen below."); done(); return; }
        boolean dev = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(a);
        boolean def = SpeechRecognizer.isRecognitionAvailable(a);
        for (boolean d : new boolean[]{true, false}) {
            if (d ? !dev : !def) continue;
            for (String snd : new String[]{"clean", "raw"}) for (String l : new String[]{"pl-PL", "en-US", "auto"}) jobs.add(new Job(snd, l, d));
        }
        if (jobs.isEmpty()) { say("No recognizer on this phone."); done(); return; }
        next();
    }

    private void next() {
        if (jobs.isEmpty()) { say("All tests done. Copy the report and send it."); done(); return; }
        Job j = jobs.remove(0);
        String name = (j.onDevice ? "on-device" : "default") + ", " + j.sound + ", " + j.lang + ": ";
        final boolean[] over = {false};
        final long[] sent = {0};
        final SpeechRecognizer r;
        final ParcelFileDescriptor[] p;
        try { r = make(j.onDevice); p = ParcelFileDescriptor.createPipe(); }
        catch (Throwable t) { say(name + "could not start: " + t); next(); return; }
        Runnable finish = () -> {
            if (over[0]) return; over[0] = true;
            try { r.destroy(); } catch (Throwable ignored) {}
            try { p[0].close(); } catch (Throwable ignored) {}
            main.postDelayed(this::next, 300);
        };
        final String[] lang = {""};
        r.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float v) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onPartialResults(Bundle b) {}
            @Override public void onEvent(int t, Bundle b) {}
            @Override public void onLanguageDetection(Bundle b) {
                lang[0] = " [detected " + b.getString(SpeechRecognizer.DETECTED_LANGUAGE) + ", confidence " + b.getInt(SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL, -1) + "]";
            }
            @Override public void onError(int e) { if (!over[0]) say(name + err(e) + after(sent[0])); finish.run(); }
            @Override public void onResults(Bundle b) {
                if (over[0]) return;
                ArrayList<String> t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                float[] c = b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
                String d = b.getString(SpeechRecognizer.DETECTED_LANGUAGE);
                say(name + "\"" + (t == null || t.isEmpty() ? "" : t.get(0)) + "\"" + (c != null && c.length > 0 ? String.format(java.util.Locale.US, " (confidence %.2f)", c[0]) : "")
                        + (d != null ? " [detected " + d + "]" : lang[0]) + after(sent[0]));
                finish.run();
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, p[0])
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, FS);
        if ("auto".equals(j.lang)) {
            ArrayList<String> both = new ArrayList<>(); both.add("pl-PL"); both.add("en-US");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL");
            if (Build.VERSION.SDK_INT >= 34) {
                i.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
                 .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both);
            }
        } else i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, j.lang);
        try { r.startListening(i); } catch (Throwable t) { say(name + "could not start: " + t); finish.run(); return; }
        final short[] s = "raw".equals(j.sound) ? raw : clean;
        new Thread(() -> { // the clip at about twice real time, then 1.5 s of silence so the recognizer hears the end; closing the pipe ends the sound
            try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(p[1])) {
                for (int at = 0; at < s.length; at += VoiceClip.CHUNK) { o.write(VoiceClip.pcm(s, at, Math.min(s.length, at + VoiceClip.CHUNK))); SystemClock.sleep(20); }
                o.write(new byte[FS * 3]);
                o.flush();
            } catch (Throwable t) { say(name + "pipe: " + t); }
            sent[0] = SystemClock.elapsedRealtime();
        }, "voicetest-pipe").start();
        main.postDelayed(() -> { if (!over[0]) { say(name + "no answer in " + TIMEOUT_MS / 1000 + " s"); finish.run(); } }, TIMEOUT_MS);
    }

    private static String after(long sent) { return sent == 0 ? " (before the sound was all sent)" : " (" + (SystemClock.elapsedRealtime() - sent) + " ms after the end of the sound)"; }

    static String err(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "error: network timeout";
            case SpeechRecognizer.ERROR_NETWORK: return "error: network";
            case SpeechRecognizer.ERROR_AUDIO: return "error: audio";
            case SpeechRecognizer.ERROR_SERVER: return "error: server";
            case SpeechRecognizer.ERROR_CLIENT: return "error: client";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "error: no speech heard";
            case SpeechRecognizer.ERROR_NO_MATCH: return "error: no match";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "error: recognizer busy";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "error: insufficient permissions";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS: return "error: too many requests";
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED: return "error: server disconnected";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED: return "error: language not supported";
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE: return "error: language not downloaded";
            case SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT: return "error: cannot check support";
            default: return "error " + e;
        }
    }

    /** Plays the last recording, raw or after the chain. */
    void play(boolean cleaned) {
        stopPlay();
        File f = new File(new File(a.getFilesDir(), "voicetest"), cleaned ? "clean.wav" : "raw.wav");
        if (!f.exists()) { say("Nothing recorded yet"); return; }
        try { player = new MediaPlayer(); player.setDataSource(f.getPath()); player.prepare(); player.start(); }
        catch (Throwable t) { say("Play failed: " + t); stopPlay(); }
    }
    void stopPlay() { if (player != null) { try { player.release(); } catch (Throwable ignored) {} player = null; } }

    /** The system's own voice screen (no permission needed), the fallback for phones below Android 13. */
    Intent systemScreen(String lang) {
        sysStart = SystemClock.elapsedRealtime();
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a to-do");
    }
    void systemResult(String lang, int res, Intent data) {
        ArrayList<String> t = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        say("System voice screen, " + lang + ": " + (res != Activity.RESULT_OK ? "cancelled (" + res + ")" : "\"" + (t == null || t.isEmpty() ? "" : t.get(0)) + "\"")
                + " (" + (SystemClock.elapsedRealtime() - sysStart) + " ms from open to answer)");
    }

    void close() { stopPlay(); }
}
