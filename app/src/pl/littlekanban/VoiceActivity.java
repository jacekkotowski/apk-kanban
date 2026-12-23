package pl.littlekanban;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The widget's microphone (PLAN.md section 15): a small window that records a voice note and saves it to the top of Later without
 * opening the app. It stops by itself after a pause (VoiceNote.Stopper), on Stop, or when the person leaves it; Cancel or Back throws it away.
 * Not exported: only the widget's own PendingIntent opens it.
 */
public class VoiceActivity extends Activity {
    private static final int REQ_MIC = 1;
    private Voice voice;
    private boolean ended;

    private int id(String name) { return getResources().getIdentifier(name, "id", getPackageName()); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(getResources().getIdentifier("voice", "layout", getPackageName()));
        setFinishOnTouchOutside(false);
        findViewById(id("v_stop")).setOnClickListener(v -> { if (voice != null) { voice.stop(); say("Saving…"); v.setEnabled(false); } });
        findViewById(id("v_cancel")).setOnClickListener(v -> cancel());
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

    private void say(String t) { ((TextView) findViewById(id("v_text"))).setText(t); }

    private void start() {
        voice = new Voice(getApplicationContext(), new Voice.Listener() {
            @Override public void level(float l) { ((ProgressBar) findViewById(id("v_level"))).setProgress(Math.round(l * 100)); }
            @Override public void done(String text, String why, byte[] dred, long ms) {
                voice = null;
                String title = Voice.save(VoiceActivity.this, text, dred, ms);
                end(title == null ? "Not saved: the board has no Later column" : "Added to Later: " + title + (why != null ? " (no words: " + why + ")" : ""));
            }
            @Override public void failed(String why) { voice = null; end(why); }
        });
        voice.start();
    }

    private void cancel() { if (voice != null) { voice.cancel(); voice = null; } end(null); }

    private void end(String toast) {
        if (ended) return;
        ended = true;
        if (toast != null) Toast.makeText(getApplicationContext(), toast, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override public void onBackPressed() { cancel(); }

    /** Leaving the window (Home, the screen going off) keeps what was said: the note stops and is saved. */
    @Override protected void onStop() {
        super.onStop();
        if (voice != null && !isChangingConfigurations()) { voice.stop(); findViewById(id("v_stop")).setVisibility(View.INVISIBLE); }
    }
}
