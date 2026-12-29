package pl.littlekanban;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * One voice note being recorded (PLAN.md section 15, phase J). The microphone at 16 kHz goes three ways at once:
 * raw, through a pipe, to Android's speech recognizer in English (Android 13+; on-device when the phone has one);
 * through FlatRaster's voice chain to the DRED coder (VoiceNote.Q), which makes the sound that is kept;
 * the chain's voice detection decides when the note ends by itself (VoiceNote.Stopper). Stop ends it at once, cancel throws it away.
 * longer() makes it a long note (PLAN.md 19, 22): pauses do not end it, a recognizer that gives up is started again, and each part is handed over
 * as soon as it is full (Listener.part). VoiceService keeps it going with the phone locked.
 * Listener calls come on the main thread. Playing a note back is Player, below.
 */
final class Voice {
    interface Listener {
        /** The level of the clean sound, 0..1, about 25 times a second. */
        void level(float l);
        /** Words of a long note, as soon as they are heard. */
        default void words(String t) {}
        /** The sound of a full part of a long note, which goes on. */
        default void part(byte[] dred, long ms) {}
        /** The note: words (may be empty; of a long note they went to words()), why there are none (or null), its DRED stream (null: the parts have it all) and length. */
        void done(String text, String why, byte[] dred, long ms);
        /** Nothing was kept: a sentence for the person. */
        void failed(String why);
    }

    static final String LANG = "en-US"; // his choice for now (2026-12-23): English dictation
    private static Boolean lib;

    /** True when this phone can run the DRED library (64-bit ARM or x86_64; the APK carries no other kind). */
    static synchronized boolean available() {
        if (lib == null) { try { lib = DredLib.bitstream() == VoiceNote.BITSTREAM; } catch (Throwable t) { lib = false; } }
        return lib;
    }

    private final Context c; private Listener l; private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean stopNow, cancelled, recording = true;
    private final VoiceNote.Stopper stopper = new VoiceNote.Stopper();
    private volatile boolean longer;
    /** The length of a part; the smoke test makes it shorter. */
    volatile long partMs = VoiceNote.PART_MS;
    /** The raw sound on its way to the recognizer (at most a minute of it), so a recognizer that is slow or starts again never holds up the microphone. */
    private final LinkedBlockingQueue<byte[]> sound = new LinkedBlockingQueue<>(60_000 / CHUNK_MS);
    private static final int CHUNK_MS = VoiceNote.CHUNK * 1000 / VoiceNote.FS;
    private volatile int session; // counts the recognizers of this note; what an earlier one still says or takes is ignored
    private long sessionStart;
    private boolean heard, any, noEnglish; // this recognizer gave words; any one did; trying again can't help
    private int fails; // recognizers in a row that gave nothing
    private SpeechRecognizer rec;
    private ParcelFileDescriptor[] pipe;
    private final StringBuilder words = new StringBuilder();
    private volatile String first; // the first piece heard: a spoken task's title comes from it (SpokenTask)
    private String why, ended; // why there are no words; why it ended before Stop
    private volatile boolean recDone;
    private boolean soundDone, delivered;
    private byte[] dred; private long ms;
    private Scribe scribe; // Whisper writes the words when its model is on the phone (0.8.0-beta4); otherwise Android's recognizer

    Voice(Context c, Listener l) { this.c = c.getApplicationContext(); this.l = l; }
    /** From now on another one hears the calls (VoiceService takes a long note over). Call on the main thread. */
    void listener(Listener n) { l = n; }

    /** Starts recording (the microphone permission must be granted). Call on the main thread. */
    void start() {
        java.io.File m = WhisperLib.model(c.getFilesDir()); Scribe.spool = new java.io.File(c.getFilesDir(), "scribe");
        if (m.exists() && WhisperLib.load()) scribe = new Scribe(WhisperLib.shared(m.getPath()), WhisperLib.EITHER, t -> main.post(() -> whisper(t)));
        else startRecognizer();
        DredLib.thread(this::record, "voice").start();
    }
    void stop() { stopNow = true; }
    /** A long note from now on. Call on the main thread. A recognizer that took the pause before the tap for the end is started again. */
    /** The orange widget's spoken task: pauses to think are allowed, at most 5 minutes (VoiceNote.Stopper.task). */
    void task() { stopper.task(); }
    String first() { return first; }

    void longer() {
        longer = true; stopper.longer();
        if (words.length() > 0) { l.words(words.toString()); words.setLength(0); }
        if (recDone && why == null && recording && !stopNow) { recDone = false; startRecognizer(); }
    }
    void cancel() { cancelled = true; stopNow = true; main.post(this::closeRecognizer); }

    /** Words from Whisper, on the main thread. */
    private void whisper(String t) {
        if (cancelled || t == null || t.isEmpty()) return;
        any = true;
        if (longer) { l.words(t); return; }
        if (words.length() > 0) words.append(' '); else first = t;
        words.append(t);
    }

    // ---- the recognizer: English, fed the raw sound through a pipe, as one segmented session that ends when the pipe closes ----
    private void startRecognizer() {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isRecognitionAvailable(c)) { why = Build.VERSION.SDK_INT < 33 ? "words need Android 13" : "this phone has no speech recognizer"; recDone = true; return; }
        try {
            boolean dev = SpeechRecognizer.isOnDeviceRecognitionAvailable(c);
            rec = dev ? SpeechRecognizer.createOnDeviceSpeechRecognizer(c) : SpeechRecognizer.createSpeechRecognizer(c);
            pipe = ParcelFileDescriptor.createPipe();
            final int my = ++session; final ParcelFileDescriptor in = pipe[1];
            heard = false;
            sessionStart = android.os.SystemClock.elapsedRealtime();
            rec.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float v) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onPartialResults(Bundle b) {}
                @Override public void onEvent(int t, Bundle b) {}
                @Override public void onSegmentResults(Bundle b) { if (my == session) add(b); }
                @Override public void onEndOfSegmentedSession() { if (my == session) recognizerDone(true); }
                @Override public void onResults(Bundle b) { if (my == session) { add(b); recognizerDone(true); } }
                @Override public void onError(int e) {
                    if (my != session) return;
                    boolean silence = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
                    if (!any && !silence) why = reason(e, dev);
                    recognizerDone(silence);
                }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANG)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, VoiceNote.FS)
                    .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
            rec.startListening(i);
            new Thread(() -> feed(in, my), "voice-words").start();
        } catch (Throwable t) { why = "the speech recognizer did not start"; if (pipe != null) { try { pipe[1].close(); } catch (Throwable ignored) {} } closeRecognizer(); recDone = true; }
    }

    /** Hands the sound to one recognizer until the sound ends, the recognizer stops listening or another takes its place. */
    private void feed(ParcelFileDescriptor in, int my) {
        try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(in)) {
            while (my == session) {
                byte[] b = sound.poll(CHUNK_MS, TimeUnit.MILLISECONDS);
                if (b != null) o.write(b);
                else if (!recording) break; // all of it was handed over: closing the pipe asks for the last words
            }
        } catch (Exception e) { /* it stopped listening early; recognizerDone decides what follows */ }
    }

    private void add(Bundle b) {
        ArrayList<String> t = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (t == null || t.isEmpty() || t.get(0) == null || t.get(0).trim().isEmpty()) return;
        heard = any = true; fails = 0;
        if (longer) { if (!cancelled) l.words(t.get(0).trim()); return; }
        if (words.length() > 0) words.append(' '); else first = t.get(0).trim();
        words.append(t.get(0).trim());
    }

    private String reason(int e, boolean dev) {
        if (e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || e == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) {
            noEnglish = true;
            if (dev) { // ask for English once; later notes get words when it is in
                try { SpeechRecognizer d = SpeechRecognizer.createOnDeviceSpeechRecognizer(c); d.triggerModelDownload(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANG)); main.postDelayed(d::destroy, 5000); }
                catch (Throwable ignored) {}
                return "English speech is not on the phone yet; it is being downloaded";
            }
            return "the phone's speech recognizer has no English";
        }
        if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER || e == SpeechRecognizer.ERROR_SERVER_DISCONNECTED) return "the speech recognizer needs the internet and could not reach it";
        if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return "the speech recognizer may not listen";
        return "the speech recognizer gave error " + e;
    }

    /** One recognizer has ended. well: with words or because of silence, not with a fault. In a long note the next one takes over the sound that
     *  is still to come: at once, or after a fault or a start without a word later and later (at most a minute), up to 30 times in a row. */
    private void recognizerDone(boolean well) {
        if (recDone) return;
        closeRecognizer();
        boolean more = recording && !stopNow || sound.size() * CHUNK_MS > 1000;
        if (longer && !cancelled && more && !noEnglish && fails < 30) {
            if (well && (heard || android.os.SystemClock.elapsedRealtime() - sessionStart > 2000)) again();
            else main.postDelayed(this::again, Math.min(60_000, 500L << Math.min(++fails, 7)));
            return;
        }
        recDone = true; deliver();
    }
    private void again() { if (recDone || cancelled || rec != null) return; startRecognizer(); if (recDone) deliver(); }
    private void closeRecognizer() {
        session++;
        if (rec != null) { try { rec.destroy(); } catch (Throwable ignored) {} rec = null; }
        if (pipe != null) { try { pipe[0].close(); } catch (Throwable ignored) {} pipe = null; }
    }

    // ---- the microphone, the chain, the coder (on a thread with a large stack: the coder is native) ----
    private void record() {
        AudioRecord ar = null;
        VoiceNote.Writer w = new VoiceNote.Writer(VoiceNote.Q);
        String fail = null; long n = 0, heard = 0; int parts = 0; // n: samples coded, heard: samples heard (parts are cut by time heard: Skip leaves silences out)
        DredLib.Coder coder = null;
        try {
            coder = new DredLib.Coder(VoiceNote.Q);
            int min = AudioRecord.getMinBufferSize(VoiceNote.FS, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            ar = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, VoiceNote.FS, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, VoiceNote.FS * 2 * 2)); // two seconds: nothing is lost while a part is closed
            if (ar.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("the microphone did not open");
            VoiceChain chain = VoiceClip.chain(); Skip skip = new Skip(CHUNK_MS);
            short[] buf = new short[VoiceNote.CHUNK], f = new short[VoiceNote.FRAME];
            ar.startRecording();
            while (!stopNow) {
                int got = 0;
                while (got < buf.length) { int k = ar.read(buf, got, buf.length - got); if (k <= 0) throw new IllegalStateException("the microphone stopped (" + k + ")"); got += k; }
                if (scribe != null) scribe.offer(buf, buf.length, heard / (double) VoiceNote.FS);
                else if (!recDone) sound.offer(VoiceClip.pcm(buf, 0, buf.length));
                skip.raw(buf);
                boolean voice = chain.process(buf, -100, 5, 1);
                // a long note leaves out long silences (Skip, PLAN.md 24); the words above still get every chunk
                java.util.List<short[]> code = longer ? skip.feed(buf, skip.sound(chain, voice)) : java.util.Collections.singletonList(buf);
                for (short[] ch : code) {
                    for (int h = 0; h < 2; h++) { System.arraycopy(ch, h * VoiceNote.FRAME, f, 0, VoiceNote.FRAME); int b = coder.frame(f); if (b >= 0) w.block(coder.buf, b); }
                    n += ch.length;
                }
                final float lv = (float) chain.level;
                main.post(() -> { if (!cancelled) l.level(lv); });
                heard += buf.length;
                if (stopper.feed(voice, CHUNK_MS) != null) break;
                if (longer && !stopNow && VoiceNote.cut(heard * 1000 / VoiceNote.FS, partMs, voice)) {
                    coder.finish(w::block); coder.close();
                    final byte[] s = w.bytes(); final long len = n * 1000 / VoiceNote.FS;
                    main.post(() -> { if (!cancelled) l.part(s, len); });
                    coder = null; coder = new DredLib.Coder(VoiceNote.Q); w = new VoiceNote.Writer(VoiceNote.Q); n = 0; heard = 0; parts++;
                }
            }
            coder.finish(w::block);
        } catch (Throwable t) { fail = t.getMessage() == null ? t.toString() : t.getMessage(); }
        finally {
            if (coder != null) coder.close();
            if (ar != null) { try { ar.stop(); } catch (Throwable ignored) {} ar.release(); }
            recording = false; // the end of the sound: feed closes the pipe and the recognizer gives its last words
            if (scribe != null) scribe.end(() -> main.post(() -> { if (!any) why = "Whisper heard no words"; recDone = true; deliver(); }));
        }
        final String bad = fail; final long len = n * 1000 / VoiceNote.FS; final byte[] s = w.bytes(); final int before = parts;
        main.post(() -> {
            if (cancelled) { closeRecognizer(); return; }
            if (before == 0 && (len < 300 || bad != null && !longer)) { closeRecognizer(); delivered = true; l.failed(bad != null ? "Nothing recorded: " + bad : "Nothing recorded"); return; }
            if (bad != null) ended = "the recording ended early: " + bad; // a long note keeps what it has
            dred = len < 300 ? null : s; ms = len; soundDone = true;
            if (!recDone && scribe == null) main.postDelayed(() -> { if (!recDone) { if (!any && why == null) why = "the speech recognizer did not answer in time"; recDone = true; closeRecognizer(); deliver(); } }, longer ? 20_000 : 8000);
            deliver();
        });
    }

    private void deliver() {
        if (delivered || cancelled || !soundDone || !recDone) return;
        delivered = true;
        l.done(words.toString().trim(), ended != null ? ended : any ? null : why, dred, ms);
    }

    /** Saves a finished note to the top of Later: the words give the title and note (Capture, as a paste); no words give "Voice note 14:05".
     *  Returns the title, or null when there is no Later column. */
    /** A spoken task (the orange widget): the first words are the title, the rest the note; the sound stays in the card. Returns the title shown, or null. */
    static String saveTask(Context c, String first, String text, byte[] dred, long ms) {
        String[] tn = SpokenTask.split(first, text);
        String title = tn[0] != null ? tn[0] : VoiceNote.plainTitle(System.currentTimeMillis(), java.util.TimeZone.getDefault());
        long id = Db.get(c).addVoiceToLater(title, tn[1], ms, text == null ? "" : text, dred);
        if (id <= 0) return null;
        String due = text == null ? null : Due.fromWords(text, java.time.LocalDate.now());
        return due != null && Db.get(c).setDue(id, due) ? title + " · " + Due.label(due, java.time.LocalDate.now()) : title;
    }

    static String save(Context c, String text, byte[] dred, long ms) {
        Capture cap = text == null || text.isEmpty() ? null : Capture.from(null, text);
        String title = cap != null ? cap.title : VoiceNote.plainTitle(System.currentTimeMillis(), java.util.TimeZone.getDefault());
        long id = Db.get(c).addVoiceToLater(title, cap != null ? cap.note : "", ms, text, dred);
        if (id <= 0) return null;
        String due = Due.fromWords(text, java.time.LocalDate.now()); // "... by Friday" sets the deadline (PLAN.md 17)
        return due != null && Db.get(c).setDue(id, due) ? title + " · " + Due.label(due, java.time.LocalDate.now()) : title;
    }

    /** Plays one note's DRED stream, decoding a second at a time ahead of the speaker. One at a time; stop() ends it. */
    static final class Player {
        private volatile boolean stop; private final Runnable end;
        Player(Runnable end) { this.end = end; }
        void play(byte[] dred) {
            DredLib.thread(() -> {
                AudioTrack at = null;
                try (DredLib.Player p = new DredLib.Player()) {
                    java.util.List<byte[]> blocks = VoiceNote.blocks(dred);
                    int min = AudioTrack.getMinBufferSize(VoiceNote.FS, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    at = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(VoiceNote.FS).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setBufferSizeInBytes(Math.max(min, VoiceNote.BLOCK_SAMPLES * 2)).setTransferMode(AudioTrack.MODE_STREAM).build();
                    at.play();
                    for (byte[] b : blocks) { if (stop) break; int k = p.block(b, b.length); at.write(p.pcm, 0, k); }
                    int total = 0; for (byte[] b : blocks) total += VoiceNote.BLOCK_SAMPLES;
                    while (!stop && at.getPlaybackHeadPosition() < total - VoiceNote.FS / 10) Thread.sleep(50); // what is buffered plays out
                    at.pause(); at.flush();
                } catch (Throwable t) { android.util.Log.e("kanban", "voice playback failed", t); }
                finally { if (at != null) { try { at.release(); } catch (Throwable ignored) {} } new Handler(Looper.getMainLooper()).post(end); }
            }, "voice-play").start();
        }
        void stop() { stop = true; }
    }
}
