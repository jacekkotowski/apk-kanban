package pl.littlekanban;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    static final String VERSION = "0.2.0-alpha5";
    private static final int DARK = Color.rgb(27, 42, 65), LIGHT = Color.rgb(246, 244, 239);
    private WebView web;
    private FrameLayout root;
    private Db db;
    private android.content.SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        db = Db.get(this);
        prefs = getSharedPreferences("kanban", MODE_PRIVATE);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBlockNetworkLoads(true); // the app never goes online
        s.setTextZoom(prefs.getInt("textZoom", 100));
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
    private int pinchStart, pinchZoom;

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
                pinchStart = pinchZoom = web.getSettings().getTextZoom();
                web.evaluateJavascript("window.keepPlace&&keepPlace()", null);
                return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d) {
                total *= d.getScaleFactor();
                int z = Pinch.zoomFor(pinchStart, total);
                if (z != pinchZoom) {
                    pinchZoom = z;
                    web.getSettings().setTextZoom(z);
                    web.evaluateJavascript("window.backToPlace&&backToPlace()", null);
                }
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) {
                if (pinchZoom != pinchStart) prefs.edit().putInt("textZoom", pinchZoom).apply();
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
        web.evaluateJavascript("window.render&&render()", null);
    }

    /** What the page may ask of Java. Every call returns at once; writes happen in one transaction. */
    final class Bridge {
        @JavascriptInterface public String version() { return VERSION; }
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
        @JavascriptInterface public int textZoom() { return prefs.getInt("textZoom", 100); }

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
    }

    /** From Android 13 notifications need a runtime permission; it is asked once, at the first session start. Refusing changes nothing in the log. */
    private void askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 || prefs.getBoolean("askedNotifications", false)) return;
        prefs.edit().putBoolean("askedNotifications", true).apply();
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7));
    }
}
