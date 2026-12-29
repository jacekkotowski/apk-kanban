package pl.littlekanban;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.Chronometer;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The widget's microphone (PLAN.md section 15): a small window that records a voice note and saves it to the top of Later without
 * opening the app. It stops by itself after a pause (VoiceNote.Stopper), on Stop, or when the person leaves it; Cancel or Back throws it away.
 * "Long note" (PLAN.md 19, 22) is for a long speech or conversation: VoiceService takes it over, and this window is then only its clock and Stop.
 * It can be closed and the phone locked; the widget's microphone, the app's Say it and the notification open it again.
 * Not exported: only the widget's own PendingIntent opens it.
 */
public class VoiceActivity extends Activity {
    private static final int REQ_MIC = 1, REQ_NOTE = 2;
    private Voice voice;
    private boolean ended;
    private long startedAt;

    private int id(String name) { return getResources().getIdentifier(name, "id", getPackageName()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(getResources().getIdentifier("voice", "layout", getPackageName()));
        setFinishOnTouchOutside(false);
        findViewById(id("v_stop")).setOnClickListener(v -> { if (VoiceService.running()) VoiceService.stopNote(); else if (voice != null) voice.stop(); else return; saving(); });
        findViewById(id("v_long")).setOnClickListener(v -> longNote());
        findViewById(id("v_cancel")).setOnClickListener(v -> cancel());
        if (VoiceService.running()) { showLong(); return; }
        if (!Voice.available()) { end("Voice notes need a phone with a 64-bit processor"); return; }
        if (checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED) start();
        else requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, REQ_MIC);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != REQ_MIC) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) start();
        else end("The microphone is not allowed: nothing recorded");
    }

    private void saving() {
        say("Saving…");
        findViewById(id("v_stop")).setEnabled(false);
        findViewById(id("v_long")).setVisibility(View.GONE);
        ((Chronometer) findViewById(id("v_clock"))).stop();
    }

    private void say(String t) { ((TextView) findViewById(id("v_text"))).setText(t); }

    private void longNote() {
        if (voice == null) return;
        voice.partMs = getIntent().getLongExtra("part", VoiceNote.PART_MS); // the smoke test asks for short parts
        VoiceService.take(this, voice, startedAt, 0);
        voice = null;
        String say = getIntent().getStringExtra("say"); // the emulator has no recognizer: the smoke test gives the words
        if (say != null) VoiceService.heard(getApplicationContext(), say);
        showLong();
    }

    private void showLong() {
        android.content.SharedPreferences p = getSharedPreferences("kanban", MODE_PRIVATE);
        if (android.os.Build.VERSION.SDK_INT >= 33 && !p.getBoolean("askedNotifications", false)) { // the notification has Stop on the locked phone; asked once, as the app does
            p.edit().putBoolean("askedNotifications", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTE);
        }
        VoiceService.ui = ui;
        android.widget.Button hide = findViewById(id("v_cancel"));
        hide.setText("Hide");
        hide.setContentDescription("Hide this window, the recording goes on");
        hide.setOnClickListener(v -> finish());
        findViewById(id("v_long")).setVisibility(View.GONE);
        say("Long note. You can lock the phone or use other apps. It goes on until you tap Stop, at most 3 hours.");
        Chronometer clock = findViewById(id("v_clock"));
        clock.setBase(VoiceService.startedAt());
        clock.setVisibility(View.VISIBLE);
        clock.start();
        if (!VoiceService.last().isEmpty()) ui.words(VoiceService.last());
        if (VoiceService.stopping()) saving();
    }

    private final VoiceService.Ui ui = new VoiceService.Ui() {
        @Override public void level(float l) { ((ProgressBar) findViewById(id("v_level"))).setProgress(Math.round(l * 100)); }
        @Override public void words(String t) { TextView w = findViewById(id("v_words")); w.setText(t); w.setVisibility(View.VISIBLE); }
        @Override public void ended() { finish(); }
    };

    /** Started by the orange widget: a spoken task (0.8.0-beta8). */
    private boolean task;

    private void start() {
        task = getIntent().getBooleanExtra("task", false);
        startedAt = SystemClock.elapsedRealtime();
        voice = new Voice(getApplicationContext(), new Voice.Listener() {
            @Override public void level(float l) { ((ProgressBar) findViewById(id("v_level"))).setProgress(Math.round(l * 100)); }
            @Override public void done(String text, String why, byte[] dred, long ms) {
                String first = voice != null ? voice.first() : null;
                voice = null;
                String title = task ? Voice.saveTask(VoiceActivity.this, first, text, dred, ms) : Voice.save(VoiceActivity.this, text, dred, ms);
                end(title == null ? "Not saved: the board has no Later column" : "Added to Later: " + title + (why != null ? " (no words: " + why + ")" : ""));
            }
            @Override public void failed(String why) { voice = null; end(why); }
        });
        if (task) voice.task();
        voice.start();
    }

    private void cancel() { if (voice != null) { voice.cancel(); voice = null; } end(null); }

    private void end(String toast) {
        if (ended) return;
        ended = true;
        if (toast != null) Toast.makeText(getApplicationContext(), toast, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override public void onBackPressed() { if (VoiceService.running()) finish(); else cancel(); } // a long note is never thrown away by a slip

    @Override protected void onDestroy() { if (VoiceService.ui == ui) VoiceService.ui = null; super.onDestroy(); }

    /** Leaving the window (Home, the screen going off) keeps what was said: a short note stops and is saved, a long one goes on. */
    @Override protected void onStop() {
        super.onStop();
        if (voice != null && !isChangingConfigurations()) { voice.stop(); findViewById(id("v_stop")).setVisibility(View.INVISIBLE); }
    }
}
