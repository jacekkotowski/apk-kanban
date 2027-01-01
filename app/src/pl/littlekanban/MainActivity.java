package pl.littlekanban;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CalendarContract;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    static final String VERSION = "0.8.0-beta10";
    private static final int DARK = Color.rgb(27, 42, 65), LIGHT = Color.rgb(246, 244, 239);
    private WebView web;
    private FrameLayout root;
    private Db db;
    private android.content.SharedPreferences prefs;
    private static final int REQ_EXPORT = 41, REQ_RESTORE = 42, REQ_CAL = 43, REQ_MIC = 44;
    private Voice voice;              // the voice note being recorded (PLAN.md 15), or null
    private long voiceCard;           // the card it goes to, or 0: a new card at the top of Later
    private Voice.Player player;      // the voice note being played, or null
    static final String ACTION_ADD = "pl.littlekanban.ADD";  // the app icon shortcut "Add to Later"
    private volatile boolean addPending;                    // the shortcut asked for the "Add to Later" sheet; the page picks it up with takeAdd()
    private String calCache; private long calAt;           // the free-time answer, kept for 60 seconds
    private Backup.Snap pendingRestore; // a chosen backup file that was read and checked, waiting for the user's yes
    private String fileResult = "";     // what the page picks up (takeFileResult): the outcome of the last file dialog

    @Override protected void onCreate(Bundle b) {
        // TinyASR for voice notes (0.8.0-beta9), its models in the APK; Whisper's downloaded model (190 MB) is removed
        Scribe.spool = new java.io.File(getFilesDir(), "scribe"); if (!VoiceService.running() && !Scribe.busy()) Scribe.clearSpool();
        Asr.dropWhisper(getFilesDir());
        super.onCreate(b);
        db = Db.get(this);
        addPending = ACTION_ADD.equals(getIntent().getAction());
        prefs = getSharedPreferences("kanban", MODE_PRIVATE);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBlockNetworkLoads(true); // the app never goes online
        density = Pinch.clamp(prefs.getInt("textZoom", 100));
        s.setTextZoom(zoom());
        web.addJavascriptInterface(new Bridge(), "Android");
        setUpPinch();
        // A WebView ignores its own padding, so the system-bar insets go on a parent layout (edge-to-edge, targetSdk 36).
        root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((View v, WindowInsets i) -> {
                android.graphics.Insets p = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                v.setPadding(p.left, p.top, p.right, p.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        setContentView(root);
        applyTheme();
        web.loadUrl("file:///android_asset/index.html");
    }

    /** Every time the app comes forward, a session that ran while it was away is settled from the clocks and its alarm re-armed. */
    @Override protected void onResume() {
        super.onResume();
        TimerAlarm.ensureChannel(this);
        TimerAlarm.handle(this);
        TimerAlarm.clearNote(this);
        if (prefs.getBoolean("startedOutside", false)) askNotificationPermissionOnce(); // a focus began on the widget: ask now, once, as the app would have
        if (web != null) web.evaluateJavascript("window.refreshNow&&refreshNow()", null); // a card may have been shared in while the app was away
    }

    /** Back closes what is open on the page (a question, a card, a sheet, the board) and only then leaves the app. The page answers true when it closed something. */
    @Override public void onBackPressed() {
        web.evaluateJavascript("!!window.backKey&&backKey()", closed -> { if (!"true".equals(closed)) super.onBackPressed(); });
    }

    /** The app icon shortcut while the app is already open (singleTask): the page opens its one-field sheet. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i != null && ACTION_ADD.equals(i.getAction())) {
            addPending = true;
            web.evaluateJavascript("window.addFromNative&&addFromNative()", null);
        }
    }

    // ---- calendar (opt-in): only the times of events are read, never a title ----
    private boolean calPerm() { return Focus.calPerm(this); }
    private boolean calOn() { return Focus.calOn(this); }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_MIC) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startVoice();
            else onVoice("{\"t\":\"failed\",\"why\":\"The microphone is not allowed. To record voice notes, allow it in the phone's settings for Little Kanban.\"}");
            return;
        }
        if (code != REQ_CAL) return;
        boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
        prefs.edit().putBoolean("calFree", ok).apply(); // refused: the switch goes back to off
        calCache = null;
        web.evaluateJavascript("window.calendarChanged&&calendarChanged(" + ok + ")", null);
    }

    private List<long[]> calendarIntervals(long from, long to) { return Focus.calendarIntervals(this, from, to); } // only times, never titles

    private static String hhmm(long t, TimeZone tz) {
        java.util.Calendar c = java.util.Calendar.getInstance(tz); c.setTimeInMillis(t);
        return String.format(java.util.Locale.US, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
    }

    private synchronized String freeState() {
        long now = System.currentTimeMillis();
        if (calCache != null && now >= calAt && now - calAt < 60_000L) return calCache;
        TimeZone tz = TimeZone.getDefault();
        long end = Calm.dayEnd(now, tz);
        Free.State st = Free.state(calendarIntervals(now, end), now, end);
        int free = Focus.freeMinutes(st, now, end);
        String r;
        try {
            org.json.JSONObject j = new org.json.JSONObject().put("kind", st.kind).put("suggest", Free.suggestMinutes(free));
            if (Free.FREE.equals(st.kind)) j.put("min", st.minutes);
            if (Free.FREE.equals(st.kind) || Free.BUSY.equals(st.kind)) j.put("until", hhmm(st.until, tz));
            r = j.toString();
        } catch (Exception e) { r = "{\"kind\":\"none\"}"; }
        calCache = r; calAt = now;
        return r;
    }

    private ScaleGestureDetector pinch;
    private int density = 100;     // the pinch size of the board in percent (saved); the WebView zoom is this times the phone's font size
    private int pinchStart;

    /** The WebView text zoom: the pinch density times the phone's font size setting (Settings, Display, Font size). */
    private int zoom() { return Pinch.effective(density, getResources().getConfiguration().fontScale); }

    /** Tells the page the density, so cards can show less (compact) or more (large). */
    private void sayDensity() { web.evaluateJavascript("window.setDensity&&setDensity(" + density + ")", null); }

    /**
     * Two fingers apart or together change the board density (70 to 170%, steps of 10), ported from Stash Reader.
     * The WebView still gets every touch; card gestures cancel themselves on a second finger. The card under the top
     * of the screen stays in place; the size is saved when the fingers are lifted.
     */
    @SuppressWarnings("ClickableViewAccessibility")
    private void setUpPinch() {
        pinch = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private float total = 1f;
            @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                total = 1f;
                pinchStart = density;
                web.evaluateJavascript("window.keepPlace&&keepPlace()", null);
                return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d) {
                total *= d.getScaleFactor();
                int z = Pinch.zoomFor(pinchStart, total);
                if (z != density) {
                    density = z;
                    web.getSettings().setTextZoom(zoom());
                    web.evaluateJavascript("window.backToPlace&&backToPlace()", null);
                }
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) {
                if (density != pinchStart) { prefs.edit().putInt("textZoom", density).apply(); sayDensity(); } // the cards are redrawn once, when the fingers are up
            }
        });
        pinch.setQuickScaleEnabled(false);
        web.setOnTouchListener((View v, MotionEvent e) -> { pinch.onTouchEvent(e); return false; });
    }

    private boolean dark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    @SuppressWarnings("deprecation")
    private void applyTheme() {
        int bg = dark() ? DARK : LIGHT;
        root.setBackgroundColor(bg);
        web.setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(dark() ? 0 : light, light);
        }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyTheme();
        web.getSettings().setTextZoom(zoom()); // the phone's font size may have changed
        web.evaluateJavascript("window.render&&render()", null);
    }

    /** What the page may ask of Java. Every call returns at once; writes happen in one transaction. */
    final class Bridge {
        @JavascriptInterface public String version() { return VERSION; }
        // a short tick when a swipe becomes armed; it follows the phone's own vibration setting and needs no permission
        @JavascriptInterface public void haptic() { runOnUiThread(() -> web.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)); }
        @JavascriptInterface public boolean dark() { return MainActivity.this.dark(); }
        @JavascriptInterface public String board() {
            try { return db.boardJson(); } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public String addCard(String columnId, String title) {
            try { return "" + db.addCard(Long.parseLong(columnId), title); } catch (Exception e) { return "0"; }
        }
        @JavascriptInterface public boolean moveCard(String cardId, String columnId, int index) {
            try { return db.moveCard(Long.parseLong(cardId), Long.parseLong(columnId), index); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean shiftCard(String cardId, int delta) {
            try { return db.shiftCard(Long.parseLong(cardId), delta); } catch (Exception e) { return false; }
        }
        /** next: the first step; null leaves it as it is, empty records "skipped". */
        @JavascriptInterface public boolean editCard(String cardId, String title, String note, String next) {
            try { return db.editCard(Long.parseLong(cardId), title, note, next); } catch (Exception e) { return false; }
        }
        /** withSteps: also archive every step of the card; false detaches the steps (they keep their family). */
        @JavascriptInterface public boolean archiveCard(String cardId, boolean withSteps) {
            try { return db.archiveCard(Long.parseLong(cardId), withSteps); } catch (Exception e) { return false; }
        }
        /** Save and clear (PLAN.md 25): {"week":n,"all":n}, how many finished cards could go. */
        @JavascriptInterface public String toClear() {
            try { return db.toClear(); } catch (Exception e) { android.util.Log.e("kanban", "toClear failed", e); return "{}"; }
        }
        /** Saves the finished cards (all, or those older than a week) to an .md file, then takes them off the board. How many went; 0 = the file could not be saved, nothing changed. */
        @JavascriptInterface public int clearFinished(boolean all) { return db.clearFinished(all, VERSION, MainActivity.this::saveDocument); }
        /** What a card in Waiting waits on (saved as the info of the move that put it there). */
        @JavascriptInterface public boolean setImpediment(String cardId, String text) {
            try { return db.setImpediment(Long.parseLong(cardId), text); } catch (Exception e) { return false; }
        }
        /** titlesJson: a JSON array of step titles; returns how many step cards were made. */
        @JavascriptInterface public int splitCard(String cardId, String titlesJson) {
            try {
                org.json.JSONArray a = new org.json.JSONArray(titlesJson);
                java.util.List<String> t = new java.util.ArrayList<>();
                for (int i = 0; i < a.length(); i++) t.add(a.optString(i, ""));
                return db.splitCard(Long.parseLong(cardId), t);
            } catch (Exception e) { return 0; }
        }
        /** The parent whose steps are all finished now ("0" when there is none). */
        @JavascriptInterface public String parentToFinish(String cardId) {
            try { return "" + db.parentToFinish(Long.parseLong(cardId)); } catch (Exception e) { return "0"; }
        }
        /** Puts text on the clipboard. The page decides what the text is; nothing leaves the phone. */
        @JavascriptInterface public boolean copyText(String text) {
            try {
                final android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                final android.content.ClipData d = android.content.ClipData.newPlainText("Little Kanban", text == null ? "" : text);
                runOnUiThread(() -> cm.setPrimaryClip(d));
                return true;
            } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean undo() { return db.undo(); }
        @JavascriptInterface public boolean renameColumn(String columnId, String name) {
            try { return db.renameColumn(Long.parseLong(columnId), name); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean setColumnRole(String columnId, String role) {
            try { return db.setColumnRole(Long.parseLong(columnId), role); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean setWipLimit(String columnId, String limit) {
            try { return db.setWipLimit(Long.parseLong(columnId), limit); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean moveColumn(String columnId, int delta) {
            try { return db.moveColumn(Long.parseLong(columnId), delta); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public String addColumn(String name) {
            try { return "" + db.addColumn(name); } catch (Exception e) { return "0"; }
        }
        @JavascriptInterface public int density() { return density; }

        // ---- quick capture and calendar ----
        /** True once after the "Add to Later" shortcut asked for its sheet. */
        @JavascriptInterface public boolean takeAdd() {
            boolean a = addPending; addPending = false;
            if (a) runOnUiThread(() -> web.postDelayed(() -> { // the sheet's field has focus; the keyboard is asked for too
                web.requestFocus();
                android.view.inputmethod.InputMethodManager m = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (m != null) m.showSoftInput(web, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }, 500));
            return a;
        }
        /** A card at the top of Later (the capture sheet); same path as sharing. Returns the id, "0" when nothing was added. */
        @JavascriptInterface public String addToLater(String title, String note) {
            try { return "" + db.addToLater(title, note); } catch (Exception e) { return "0"; }
        }
        /** A card with a note in this column (a long text pasted into an add field, PLAN.md 14.1); its id, "0" on failure. */
        @JavascriptInterface public String addCardNote(String columnId, String title, String note) {
            try { return "" + db.addCard(Long.parseLong(columnId), title, note == null ? "" : note); } catch (Exception e) { return "0"; }
        }
        /** A pasted text split as Share splits it (Capture): the title, a line break, then the note; "" when there is nothing. */
        @JavascriptInterface public String capture(String text) {
            Capture c = Capture.from(null, text);
            return c == null ? "" : c.title + "\n" + c.note;
        }
        // ---- voice notes (PLAN.md 15): events come back in onVoice({t: level|saved|failed|played}) ----
        @JavascriptInterface public boolean voiceReady() { return Voice.available(); }
        /** card: the card the note goes to, 0 for a new card at the top of Later. */
        @JavascriptInterface public void voiceStart(long card) {
            runOnUiThread(() -> {
                if (voice != null) return;
                voiceCard = card;
                if (checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED) startVoice();
                else requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, REQ_MIC);
            });
        }
        /** The note being recorded goes on as a long one (VoiceService), in a window of its own. */
        @JavascriptInterface public void voiceLong() {
            runOnUiThread(() -> { if (voice == null) return; Voice v = voice; voice = null; VoiceService.take(MainActivity.this, v, voiceAt, voiceCard); startActivity(new Intent(MainActivity.this, VoiceActivity.class)); });
        }
        /** True when a long note is running: its window opens. */
        @JavascriptInterface public boolean voiceShowLong() {
            if (!VoiceService.running()) return false;
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, VoiceActivity.class)));
            return true;
        }
        @JavascriptInterface public void voiceStop() { runOnUiThread(() -> { if (voice != null) voice.stop(); }); }
        @JavascriptInterface public void voiceCancel() { runOnUiThread(() -> { if (voice != null) { voice.cancel(); voice = null; } }); }
        @JavascriptInterface public String voiceNotes(long card) { try { return db.voiceNotesJson(card); } catch (Exception e) { return "[]"; } }
        @JavascriptInterface public void voicePlay(long id) {
            runOnUiThread(() -> {
                stopPlaying();
                byte[] a = db.voiceAudio(id);
                if (a == null) return;
                final Voice.Player[] me = new Voice.Player[1];
                me[0] = new Voice.Player(() -> { if (player == me[0]) player = null; onVoice("{\"t\":\"played\",\"id\":" + id + "}"); });
                player = me[0]; player.play(a);
            });
        }
        @JavascriptInterface public void voicePlayStop() { runOnUiThread(MainActivity.this::stopPlaying); }
        // ---- sending to another app (PLAN.md 21) ----
        @JavascriptInterface public void shareCard(String title, String note) {
            String t = Capture.shared(title, note);
            runOnUiThread(() -> { try { Send.text(MainActivity.this, title, t); } catch (Exception e) { android.util.Log.e("kanban", "share failed", e); } });
        }
        /** One recording as a file; the page hears {t: "sent", ok}. name: what the file is called, without .m4a. */
        @JavascriptInterface public void voiceShare(long id, String title, String name) {
            DredLib.thread(() -> {
                java.io.File f = null;
                try { byte[] a = db.voiceAudio(id); if (a != null) f = Send.m4a(MainActivity.this, a, name); }
                catch (Throwable e) { android.util.Log.e("kanban", "voice share failed", e); }
                final java.io.File file = f;
                runOnUiThread(() -> {
                    boolean ok = file != null;
                    if (ok) try { Send.file(MainActivity.this, title, file); } catch (Exception e) { ok = false; android.util.Log.e("kanban", "voice share failed", e); }
                    onVoice("{\"t\":\"sent\",\"ok\":" + ok + "}");
                });
            }, "voice-share").start();
        }
        @JavascriptInterface public boolean voiceDelete(long id) { return db.deleteVoiceNote(id); }
        @JavascriptInterface public boolean calendarOn() { return calOn(); }
        /** "on", "off", or "asking" (the permission dialog is open; the page hears the answer in calendarChanged). */
        @JavascriptInterface public String setCalendar(boolean on) {
            calCache = null;
            if (!on) { prefs.edit().putBoolean("calFree", false).apply(); return "off"; }
            if (calPerm()) { prefs.edit().putBoolean("calFree", true).apply(); return "on"; }
            runOnUiThread(() -> requestPermissions(new String[]{"android.permission.READ_CALENDAR"}, REQ_CAL));
            return "asking";
        }
        /** {"kind":"busy"|"free"|"rest"|"none","until":"HH:MM","min":n,"suggest":10|25|50}; "none" when the switch is off or the calendar cannot be read. */
        @JavascriptInterface public String freeState() { try { return MainActivity.this.freeState(); } catch (Exception e) { return "{\"kind\":\"none\"}"; } }
        /** Opens the calendar app's own "new event" screen, filled in. Nothing is stored here. False when no calendar app exists. */
        @JavascriptInterface public boolean planIt(String title, String description) {
            try {
                long now = System.currentTimeMillis(); TimeZone tz = TimeZone.getDefault();
                long end = Calm.dayEnd(now, tz);
                java.util.Calendar tom = java.util.Calendar.getInstance(tz); tom.setTimeInMillis(end); tom.set(java.util.Calendar.HOUR_OF_DAY, 9);
                long begin = Free.suggestStart(calendarIntervals(now, end), now, end, tom.getTimeInMillis());
                final Intent i = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.Events.TITLE, title == null ? "" : title).putExtra(CalendarContract.Events.DESCRIPTION, description == null ? "" : description)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + Free.SLOT);
                final java.util.concurrent.FutureTask<Boolean> t = new java.util.concurrent.FutureTask<>(() -> {
                    try { startActivity(i); return true; } catch (ActivityNotFoundException e) { return false; }
                });
                runOnUiThread(t);
                return t.get(3, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception e) { android.util.Log.e("kanban", "planIt failed", e); return false; }
        }

        // ---- weekly review: the rules are in Review.java; the settings are in the prefs table (review_day, review_last, review_notnow) ----
        /** The review day: 0 = Sunday to 6 = Saturday, -1 = off. */
        @JavascriptInterface public int reviewDay() {
            try { String v = db.pref("review_day", "0"); return "off".equals(v) ? Review.OFF : Math.max(0, Math.min(6, Integer.parseInt(v))); } catch (Exception e) { return 0; }
        }
        @JavascriptInterface public boolean setReviewDay(int v) {
            try { db.setPref("review_day", v < 0 || v > 6 ? "off" : "" + v); return true; } catch (Exception e) { return false; }
        }
        /** True when the quiet line "Weekly review" should show on the Doing screen. */
        @JavascriptInterface public boolean reviewDue() {
            try {
                return Review.due(System.currentTimeMillis(), TimeZone.getDefault(), reviewDay(), Long.parseLong(db.pref("review_last", "0")), Long.parseLong(db.pref("review_notnow", "0")));
            } catch (Exception e) { return false; }
        }
        /** "Not now": the line stays away until tomorrow. */
        @JavascriptInterface public boolean reviewNotNow() {
            try { db.setPref("review_notnow", "" + Calm.dayStart(System.currentTimeMillis(), TimeZone.getDefault())); return true; } catch (Exception e) { return false; }
        }
        /** "Finish review": the time of this review is kept (wall clock). */
        @JavascriptInterface public boolean reviewDone() {
            try { db.setPref("review_last", "" + System.currentTimeMillis()); return true; } catch (Exception e) { return false; }
        }
        @JavascriptInterface public String reviewData() {
            try { return db.reviewJson(); } catch (Exception e) { android.util.Log.e("kanban", "reviewData failed", e); return "{}"; }
        }

        // ---- focus timer: the rules are in Timer.java, the storage in Db; session writes never touch the board's Undo ----
        /** The open session with its live seconds, the uncertain ones and the latest closed one. Also settles what must be settled. */
        @JavascriptInterface public String timerState() {
            try { TimerAlarm.tick(MainActivity.this); return db.timerJson(); } catch (Exception e) { android.util.Log.e("kanban", "timerState failed", e); return "{}"; }
        }
        @JavascriptInterface public String startTimer(String cardId, String mode, int minutes) {
            try {
                long id = Focus.start(MainActivity.this, db, Long.parseLong(cardId), mode, minutes); // the widget's Start goes the same way
                if (id > 0) askNotificationPermissionOnce();
                return "" + id;
            } catch (Exception e) { android.util.Log.e("kanban", "startTimer failed", e); return "0"; }
        }
        @JavascriptInterface public boolean pauseTimer() { return Focus.pause(MainActivity.this, db); }
        @JavascriptInterface public boolean resumeTimer() { return Focus.resume(MainActivity.this, db); }
        @JavascriptInterface public boolean stopTimer() { return Focus.stop(MainActivity.this, db); }
        @JavascriptInterface public String cardSessions(String cardId) {
            try { return db.sessionsJson(Long.parseLong(cardId)); } catch (Exception e) { return "[]"; }
        }
        @JavascriptInterface public boolean correctSession(String sessionId, int minutes, String reason) {
            try { return db.correctSession(Long.parseLong(sessionId), minutes, reason); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean setMemo(String sessionId, String text) {
            try { return db.setMemo(Long.parseLong(sessionId), text); } catch (Exception e) { return false; }
        }
        /** A card's deadline (PLAN.md 17): an ISO day, "" takes it away. */
        @JavascriptInterface public boolean setDue(String id, String day) {
            try { return db.setDue(Long.parseLong(id), day); } catch (Exception e) { return false; }
        }
        /** The deadline said in a to-do ("... by Friday") as an ISO day, or "". */
        @JavascriptInterface public String dueFrom(String text) { String d = Due.fromWords(text, java.time.LocalDate.now()); return d == null ? "" : d; }
        /** "by Sat 26 Dec" for an ISO day, or "". */
        @JavascriptInterface public String dueLabel(String day) { String d = Due.valid(day); return d == null ? "" : Due.label(d, java.time.LocalDate.now()); }
        /** The id of the last session the quiet "What did you do?" note was shown for (pref memo_asked), so it is shown once. */
        @JavascriptInterface public String memoAsked() { return db.pref("memo_asked", "0"); }
        @JavascriptInterface public boolean setMemoAsked(String id) {
            try { Long.parseLong(id); db.setPref("memo_asked", id); return true; } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean keepSession(String sessionId) {
            try { return db.keepSession(Long.parseLong(sessionId)); } catch (Exception e) { return false; }
        }
        /** A 5 minute break is never written to the work log; it rings when it is over (TimerAlarm). */
        @JavascriptInterface public void startBreak() { TimerAlarm.startBreak(MainActivity.this); }
        @JavascriptInterface public void endBreak() { TimerAlarm.endBreak(MainActivity.this); }
        @JavascriptInterface public int breakLeft() { return TimerAlarm.breakLeft(MainActivity.this); }

        // ---- phase 5: statistics, the quiet adviser, backup and exports ----
        /** The numbers of a period: 0 today, 1 week, 2 month, 3 all. */
        @JavascriptInterface public String stats(String period) {
            try { return db.statsJson(Integer.parseInt(period)); } catch (Exception e) { android.util.Log.e("kanban", "stats failed", e); return "{}"; }
        }
        /** The one note for the Doing screen, or "{}". */
        @JavascriptInterface public String adviser() {
            try { return db.adviserJson(); } catch (Exception e) { android.util.Log.e("kanban", "adviser failed", e); return "{}"; }
        }
        @JavascriptInterface public boolean adviserDismiss(String key, String sig) {
            try { return db.adviserDismiss(key, sig); } catch (Exception e) { return false; }
        }
        /** Opens the system "save as" dialog for backup, markdown, csv_sessions, csv_intervals or csv_events. The outcome comes back by takeFileResult(). */
        @JavascriptInterface public boolean exportFile(String kind) {
            final String[] info = exportInfo(kind);
            if (info == null) return false;
            prefs.edit().putString("pendingExport", kind).apply();
            final Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(info[0]).putExtra(Intent.EXTRA_TITLE, info[1]);
            runOnUiThread(() -> {
                try { startActivityForResult(i, REQ_EXPORT); } catch (Exception e) { putFileResult("{\"kind\":\"error\",\"ok\":false,\"msg\":\"This phone has no app to save files with\"}"); }
            });
            return true;
        }
        /** Opens the system "open file" dialog for a backup. The file is read and checked; the page then asks the user before anything is replaced. */
        @JavascriptInterface public boolean restoreFile() {
            final Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            runOnUiThread(() -> {
                try { startActivityForResult(i, REQ_RESTORE); } catch (Exception e) { putFileResult("{\"kind\":\"error\",\"ok\":false,\"msg\":\"This phone has no app to open files with\"}"); }
            });
            return true;
        }
        /** The user said yes: a copy of the current data goes to the app's files, then the board is replaced in one transaction. Returns {"ok":..,"msg":..}. */
        @JavascriptInterface public String confirmRestore() {
            Backup.Snap s = pendingRestore;
            if (s == null) return restoreAnswer(false, "Choose a backup file first");
            try {
                String text = Backup.write(db.backupSnap(VERSION));
                String name = "before-restore-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(new java.util.Date()) + ".json";
                java.io.File f = new java.io.File(getFilesDir(), name);
                try (java.io.OutputStream o = new java.io.FileOutputStream(f)) { o.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
                pruneAutoBackups();
            } catch (Exception e) {
                android.util.Log.e("kanban", "automatic backup failed", e);
                return restoreAnswer(false, "A copy of the current data could not be saved first, so nothing was changed");
            }
            String why = db.restore(s);
            if (why != null) return restoreAnswer(false, why);
            pendingRestore = null;
            TimerAlarm.sync(MainActivity.this, db);
            return restoreAnswer(true, "Restored. The data from before is kept in the app's files");
        }
        /** The outcome of the last file dialog (JSON), once; then "". */
        @JavascriptInterface public String takeFileResult() { synchronized (MainActivity.this) { String r = fileResult; fileResult = ""; return r; } }
    }

    private static String restoreAnswer(boolean ok, String msg) {
        try { return new org.json.JSONObject().put("ok", ok).put("msg", msg).toString(); } catch (Exception e) { return "{\"ok\":false}"; }
    }

    /** A new text file in Documents/Little Kanban, where a long note's file is too (no permission needed; before Android 10 in the app's own folder). True only when it reads back the same. */
    private boolean saveDocument(String name, String text) {
        byte[] b = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Uri uri = null;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name); // a second file of the same day gets " (1)"
                v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/markdown");
                v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Documents/Little Kanban");
                uri = getContentResolver().insert(android.provider.MediaStore.Files.getContentUri("external"), v);
            } else {
                java.io.File d = getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS), f = new java.io.File(d, name);
                for (int i = 1; f.exists(); i++) f = new java.io.File(d, name.replace(".md", " (" + i + ").md"));
                uri = Uri.fromFile(f);
            }
            try (java.io.OutputStream o = getContentResolver().openOutputStream(uri, "w")) { o.write(b); }
            java.io.ByteArrayOutputStream got = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) { byte[] p = new byte[16384]; int n; while ((n = in.read(p)) > 0) got.write(p, 0, n); }
            if (java.util.Arrays.equals(b, got.toByteArray())) return true;
            throw new java.io.IOException("the file reads back differently");
        } catch (Exception e) {
            android.util.Log.e("kanban", "finished cards: file not saved", e);
            try { if (uri != null && "content".equals(uri.getScheme())) getContentResolver().delete(uri, null, null); } catch (Exception x) { /* an unfinished file stays */ }
            return false;
        }
    }

    private synchronized void putFileResult(String json) { fileResult = json; }

    /** {mime type, file name} of an export, or null for a kind that does not exist. */
    private static String[] exportInfo(String kind) {
        String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        if ("backup".equals(kind)) return new String[]{"application/json", "little-kanban-backup-" + day + ".json"};
        if ("markdown".equals(kind)) return new String[]{"text/markdown", "little-kanban-board-" + day + ".md"};
        if ("csv_sessions".equals(kind)) return new String[]{"text/csv", "little-kanban-sessions-" + day + ".csv"};
        if ("csv_intervals".equals(kind)) return new String[]{"text/csv", "little-kanban-intervals-" + day + ".csv"};
        if ("csv_events".equals(kind)) return new String[]{"text/csv", "little-kanban-card-events-" + day + ".csv"};
        return null;
    }

    /** Only the last three automatic copies made before a restore are kept. */
    private void pruneAutoBackups() {
        java.io.File[] fs = getFilesDir().listFiles((d, n) -> n.startsWith("before-restore-") && n.endsWith(".json"));
        if (fs == null || fs.length <= 3) return;
        java.util.Arrays.sort(fs, (a, b) -> a.getName().compareTo(b.getName()));
        for (int i = 0; i < fs.length - 3; i++) fs[i].delete();
    }

    private long voiceAt; // when the note being recorded began
    private void onVoice(String json) { web.evaluateJavascript("window.onVoice&&onVoice(" + json + ")", null); }
    private void stopPlaying() { if (player != null) { player.stop(); player = null; } }

    /** Records a voice note; as soon as it ends it is saved to its card (voiceCard) or as a new card at the top of Later (Voice.save). */
    private void startVoice() {
        if (voice != null) return;
        stopPlaying();
        final long card = voiceCard;
        voice = new Voice(this, new Voice.Listener() {
            @Override public void level(float l) { onVoice("{\"t\":\"level\",\"v\":" + Math.round(l * 100) / 100.0 + "}"); }
            @Override public void done(String text, String why, byte[] dred, long ms) {
                voice = null;
                String title = card == 0 ? Voice.save(MainActivity.this, text, dred, ms) : db.addVoiceToCard(card, ms, text, dred) ? "" : null;
                try {
                    org.json.JSONObject j = new org.json.JSONObject().put("t", title == null ? "failed" : "saved").put("title", title == null ? "" : title).put("card", card).put("words", text != null && !text.isEmpty());
                    if (title == null) j.put("why", card == 0 ? "The note could not be saved: the board has no Later column" : "The note could not be saved: the card is no longer on the board");
                    else if (why != null) j.put("why", why);
                    onVoice(j.toString());
                } catch (Exception ignored) {}
            }
            @Override public void failed(String why) { voice = null; onVoice("{\"t\":\"failed\",\"why\":" + org.json.JSONObject.quote(why) + "}"); }
        });
        voiceAt = android.os.SystemClock.elapsedRealtime();
        voice.start();
    }

    /** The system file dialogs answer here. The file work runs off the main thread; the page picks the outcome up with takeFileResult(). */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_EXPORT && req != REQ_RESTORE) return;
        if (res != RESULT_OK || data == null || data.getData() == null) return; // cancelled: nothing to say
        final Uri uri = data.getData();
        final String kind = req == REQ_EXPORT ? prefs.getString("pendingExport", "") : "restore";
        new Thread(() -> {
            try {
                if (req == REQ_EXPORT) {
                    String text = db.exportText(kind, VERSION);
                    if (text == null) throw new Exception("unknown export " + kind);
                    try (java.io.OutputStream o = getContentResolver().openOutputStream(uri, "wt")) { o.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
                    putFileResult(new org.json.JSONObject().put("kind", kind).put("ok", true).toString());
                } else {
                    java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                        byte[] b = new byte[16384]; int n; long total = 0;
                        while ((n = in.read(b)) > 0) { total += n; if (total > 64L * 1024 * 1024) throw new Exception("This file is too big to be a backup"); buf.write(b, 0, n); }
                    }
                    Backup.Snap s = Backup.read(new String(buf.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                    String bad = Backup.check(s, Db.VERSION);
                    if (bad != null) throw new Exception(bad);
                    pendingRestore = s;
                    putFileResult(new org.json.JSONObject().put("kind", "restore-chosen").put("ok", true).put("cards", s.count("cards")).put("sessions", s.count("work_sessions"))
                            .put("saved", s.exported).put("app", s.app).toString());
                }
            } catch (Exception e) {
                android.util.Log.e("kanban", "file dialog failed", e);
                try { putFileResult(new org.json.JSONObject().put("kind", req == REQ_EXPORT ? kind : "restore-chosen").put("ok", false)
                        .put("msg", req == REQ_EXPORT ? "The file could not be saved" : (e.getMessage() == null ? "The file could not be read" : e.getMessage())).toString()); } catch (Exception x) { putFileResult(""); }
            }
        }).start();
    }

    /** From Android 13 notifications need a runtime permission; it is asked once, at the first session start in the app, or at the first opening after a start on the widget. Refusing changes nothing in the log. */
    private void askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 || prefs.getBoolean("askedNotifications", false)) return;
        prefs.edit().putBoolean("askedNotifications", true).apply();
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7));
    }
}
