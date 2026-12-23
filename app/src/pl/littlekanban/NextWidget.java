package pl.littlekanban;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

/**
 * The home-screen widget: the next thing (#1 in Doing) and its Start (PLAN.md section 12), and + and 🎤 for a to-do (section 15). It only paints what WidgetModel decides. Nothing ticks from
 * here: the clock is a Chronometer that Android draws itself, and updatePeriodMillis is 0. refresh() is called after every change (see Db.changed).
 * Exported only so the launcher can send APPWIDGET_UPDATE; the button taps go to WidgetAction, which is not exported.
 */
public class NextWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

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
            m.updateAppWidget(ids, views(c, WidgetModel.build(doing, open, mins, SystemClock.elapsedRealtime())));
        } catch (Exception e) { android.util.Log.e("kanban", "widget refresh failed", e); }
    }

    private static int id(Context c, String name, String type) { return c.getResources().getIdentifier(name, type, c.getPackageName()); }

    private static RemoteViews views(Context c, WidgetModel.View v) {
        RemoteViews r = new RemoteViews(c.getPackageName(), id(c, "widget_next", "layout"));
        int title = id(c, "w_title", "id"), sub = id(c, "w_sub", "id"), clock = id(c, "w_clock", "id"), btn = id(c, "w_button", "id"), area = id(c, "w_area", "id");
        r.setTextViewText(title, v.title);
        r.setTextViewText(sub, v.sub);
        r.setViewVisibility(sub, v.sub.isEmpty() ? View.GONE : View.VISIBLE);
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
        r.setViewVisibility(btn, has ? View.VISIBLE : View.GONE);
        if (has) {
            r.setTextViewText(btn, v.button);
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
