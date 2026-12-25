package pl.littlekanban;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

/**
 * The home-screen widget: the next thing (#1 in Doing) and its Start (PLAN.md section 12), and + and 🎤 for a to-do (section 15). It only paints what WidgetModel decides. Nothing ticks from
 * here: the clock is a Chronometer that Android draws itself, and updatePeriodMillis is 0. refresh() is called after every change (see Db.changed).
 * Exported only so the launcher can send APPWIDGET_UPDATE; the button taps go to WidgetAction, which is not exported.
 */
public class NextWidget extends AppWidgetProvider {
    private static final String SAY = "🎤 Say it", TODO = "+ To-do";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    /** He made it higher or lower: other lines fit now. */
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) { refresh(c); }

    /** Paints every placed widget from the database; does nothing when none is placed. Never throws. */
    static void refresh(Context context) {
        try {
            Context c = context.getApplicationContext();
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, NextWidget.class));
            if (ids == null || ids.length == 0) return;
            Db db = Db.get(c);
            java.util.List<WidgetModel.Card> doing = db.doingCards();
            WidgetModel.Open open = db.widgetOpen();
            int mins = open == null && !doing.isEmpty() ? Focus.startMinutes(c, db) : 20; // the length only shows on a ready card
            WidgetModel.View v = WidgetModel.build(doing, open, mins, SystemClock.elapsedRealtime());
            for (int i : ids) {
                Bundle o = m.getAppWidgetOptions(i); // the launcher's sizes in dp; the narrowest and the highest are those of an upright phone
                m.updateAppWidget(i, views(c, v, mins, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)));
            }
        } catch (Exception e) { android.util.Log.e("kanban", "widget refresh failed", e); }
    }

    private static int id(Context c, String name, String type) { return c.getResources().getIdentifier(name, type, c.getPackageName()); }

    /**
     * What fits (WidgetModel.fit), measured with this phone's own font (some makers' are higher and wider than Roboto) at the font size he chose.
     * 84 dp are the edges, the + and the gaps of widget_next.xml, 32 the button's own; a size the launcher does not name (0) counts as a small cell.
     */
    private static WidgetModel.Fit fit(Context c, WidgetModel.View v, int wideDp, int highDp, boolean mic, boolean high) {
        float scale = c.getResources().getConfiguration().fontScale / 100, sp = line(c);
        Paint p = new Paint();
        p.setTextSize(100);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        float button = Math.max(48, p.measureText(v.button) * 16 * scale + 32), room = high ? wideDp - 24 : (wideDp > 0 ? wideDp : 300) - 84 - (mic ? 48 : 0) - button;
        return WidgetModel.fit(v, high ? highDp - WidgetModel.ROW : highDp > 0 ? highDp : 72, sp,
                room / (p.measureText(v.countdown ? "00:00" : "0:00:00") * scale));
    }

    /** How high a line is, in dp for each sp of its text size, with this phone's font; 2: a line is rounded up to whole pixels. */
    private static float line(Context c) {
        Paint p = new Paint();
        p.setTextSize(100);
        Paint.FontMetrics m = p.getFontMetrics();
        return (m.descent - m.ascent + 2) * c.getResources().getConfiguration().fontScale / 100;
    }

    /** Whether the row of a high widget has room for these buttons (each: 16 dp of its own edges; 24 those of the widget, 8 a gap); "" is a button not shown. */
    private static boolean fits(Context c, int wideDp, String... labels) {
        Paint p = new Paint();
        p.setTextSize(100);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        float need = 24 - 8;
        for (String s : labels) if (!s.isEmpty()) need += Math.max(48, p.measureText(s) * 16 * c.getResources().getConfiguration().fontScale / 100 + 18) + 8;
        return need <= wideDp;
    }

    /** Low (one cell): + and 🎤 beside the title. High (two cells): the same buttons in a row of their own, with the words of the app's own dock. */
    private static RemoteViews views(Context c, WidgetModel.View v, int mins, int wideDp, int highDp) {
        boolean high = wideDp > 0 && WidgetModel.high(highDp, line(c));
        RemoteViews r = new RemoteViews(c.getPackageName(), id(c, high ? "widget_high" : "widget_next", "layout"));
        int title = id(c, "w_title", "id"), sub = id(c, "w_sub", "id"), clock = id(c, "w_clock", "id"), btn = id(c, "w_button", "id"), area = id(c, "w_area", "id");
        WidgetModel.Fit fit = fit(c, v, wideDp, highDp, Voice.available(), high);
        r.setTextViewText(title, v.title);
        r.setInt(title, "setMaxLines", fit.lines);
        r.setViewVisibility(title, fit.lines > 0 ? View.VISIBLE : View.GONE);
        r.setTextViewText(sub, v.sub);
        r.setViewVisibility(sub, fit.sub ? View.VISIBLE : View.GONE);
        r.setTextViewTextSize(clock, TypedValue.COMPLEX_UNIT_SP, fit.clockSp);
        r.setContentDescription(area, v.openDesc);
        r.setOnClickPendingIntent(area, open(c, 0)); // the title area and the whole widget open the app
        r.setOnClickPendingIntent(id(c, "w_root", "id"), open(c, 0));
        r.setOnClickPendingIntent(id(c, "w_add", "id"), add(c)); // + in every state: the to-do with no fuss (PLAN.md 15)
        int mic = id(c, "w_mic", "id");
        r.setViewVisibility(mic, Voice.available() ? View.VISIBLE : View.GONE); // the DRED library runs only on 64-bit phones
        r.setOnClickPendingIntent(mic, PendingIntent.getActivity(c, 111, new Intent(c, VoiceActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        r.setViewVisibility(clock, v.clock ? View.VISIBLE : View.GONE);
        if (v.clock) { // the countdown flag first: a still clock is drawn when its base is set
            r.setChronometerCountDown(clock, v.countdown);
            r.setChronometer(clock, v.base, null, v.running);
        }
        boolean has = !WidgetModel.NONE.equals(v.action);
        String label = v.button;
        if (high) { // before anything is cut: a shorter label, then + and 🎤 without their words
            boolean words = false, fits = false;
            for (int signs = 0; signs < 2 && !fits; signs++) for (String l : WidgetModel.labels(v, mins)) {
                words = signs == 0;
                label = l;
                if (fits = fits(c, wideDp, words ? TODO : "+", Voice.available() ? words ? SAY : "🎤" : "", has ? l : "")) break;
            }
            r.setTextViewText(id(c, "w_add", "id"), words ? TODO : "+");
            r.setTextViewText(mic, words ? SAY : "🎤");
        }
        r.setViewVisibility(btn, has ? View.VISIBLE : View.GONE);
        if (has) {
            r.setTextViewText(btn, label);
            r.setContentDescription(btn, v.buttonDesc);
            r.setOnClickPendingIntent(btn, WidgetModel.OPEN.equals(v.action) ? open(c, 1) : WidgetAction.intent(c, v.action, v.id));
        }
        return r;
    }

    /** The app with its "Add to Later" sheet open: the same intent as the app icon's shortcut (MainActivity.ACTION_ADD). */
    private static PendingIntent add(Context c) {
        Intent i = new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_ADD).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 110, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** The app, at Doing: an explicit activity intent, immutable. */
    private static PendingIntent open(Context c, int code) {
        Intent i = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 100 + code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
