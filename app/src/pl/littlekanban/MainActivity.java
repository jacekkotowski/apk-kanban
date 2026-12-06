package pl.littlekanban;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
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
    static final String VERSION = "0.3.0-alpha1";
    private static final int DARK = Color.rgb(27, 42, 65), LIGHT = Color.rgb(246, 244, 239);
    private WebView web;
    private FrameLayout root;
    private Db db;
    private android.content.SharedPreferences prefs;
    private static final int REQ_EXPORT = 41, REQ_RESTORE = 42;
    private Backup.Snap pendingRestore; // a chosen backup file that was read and checked, waiting for the user's yes
    private String fileResult = "";     // what the page picks up (takeFileResult): the outcome of the last file dialog

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        db = Db.get(this);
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

        // ---- focus timer: the rules are in Timer.java, the storage in Db; session writes never touch the board's Undo ----
        /** The open session with its live seconds, the uncertain ones and the latest closed one. Also settles what must be settled. */
        @JavascriptInterface public String timerState() {
            try { TimerAlarm.tick(MainActivity.this); return db.timerJson(); } catch (Exception e) { android.util.Log.e("kanban", "timerState failed", e); return "{}"; }
        }
        @JavascriptInterface public String startTimer(String cardId, String mode, int minutes) {
            try {
                TimerAlarm.handle(MainActivity.this); // a countdown that ended while the app was away is settled first
                long id = db.startSession(Long.parseLong(cardId), mode, minutes * 60L);
                if (id > 0) { TimerAlarm.sync(MainActivity.this, db); askNotificationPermissionOnce(); }
                return "" + id;
            } catch (Exception e) { android.util.Log.e("kanban", "startTimer failed", e); return "0"; }
        }
        @JavascriptInterface public boolean pauseTimer() { boolean ok = db.pauseSession(); TimerAlarm.sync(MainActivity.this, db); return ok; }
        @JavascriptInterface public boolean resumeTimer() { boolean ok = db.resumeSession(); TimerAlarm.sync(MainActivity.this, db); return ok; }
        @JavascriptInterface public boolean stopTimer() { boolean ok = db.stopSession(); TimerAlarm.sync(MainActivity.this, db); return ok; }
        @JavascriptInterface public String cardSessions(String cardId) {
            try { return db.sessionsJson(Long.parseLong(cardId)); } catch (Exception e) { return "[]"; }
        }
        @JavascriptInterface public boolean correctSession(String sessionId, int minutes, String reason) {
            try { return db.correctSession(Long.parseLong(sessionId), minutes, reason); } catch (Exception e) { return false; }
        }
        @JavascriptInterface public boolean keepSession(String sessionId) {
            try { return db.keepSession(Long.parseLong(sessionId)); } catch (Exception e) { return false; }
        }
        /** A 5 minute break is only a countdown in the preferences: it is never written to the work log. */
        @JavascriptInterface public boolean startBreak() { prefs.edit().putLong("breakEnd", System.currentTimeMillis() + 5 * 60_000L).apply(); return true; }
        @JavascriptInterface public int breakLeft() {
            long left = prefs.getLong("breakEnd", 0) - System.currentTimeMillis();
            return left > 5 * 60_000L ? 0 : (int) Math.max(0, left / 1000);
        }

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

    /** From Android 13 notifications need a runtime permission; it is asked once, at the first session start. Refusing changes nothing in the log. */
    private void askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 || prefs.getBoolean("askedNotifications", false)) return;
        prefs.edit().putBoolean("askedNotifications", true).apply();
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7));
    }
}
