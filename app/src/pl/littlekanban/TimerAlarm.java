package pl.littlekanban;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;

/**
 * The alarm of a focus countdown and its "Focus finished" notification (PLAN.md sections 5 and 18), and the same for the 5 minute break.
 * An exact alarm that also runs while the phone sleeps: an inexact one may come up to an hour late, which is no timer. No foreground
 * service, no boot receiver. The alarm is lost at a reboot; the next app start settles the session from the clocks (Timer), so nothing
 * depends on the alarm for the log.
 */
public class TimerAlarm extends BroadcastReceiver {
    static final String CHANNEL = "focus_timer";
    private static final String BREAK = "pl.littlekanban.BREAK_OVER";
    private static final long BREAK_MS = 5 * 60_000L;

    @Override public void onReceive(Context c, Intent i) {
        if (i != null && BREAK.equals(i.getAction())) breakOver(c);
        else handle(c);
    }

    /** Settles the open session, notifies when a countdown has just finished, and sets the alarm for what is still running. */
    static void handle(Context c) {
        Db db = Db.get(c);
        Db.Done d = db.recover();
        if (d != null) notifyDone(c, d);
        sync(c, db);
        NextWidget.refresh(c); // the widget's clock may have run out, or a stretch been settled, while nobody looked
    }

    /** The once-a-second check while the page is open: settles only, and touches the alarm only when a countdown just ended. */
    static void tick(Context c) {
        Db db = Db.get(c);
        Db.Done d = db.recover();
        if (d != null) { notifyDone(c, d); sync(c, db); NextWidget.refresh(c); }
    }

    /** Arms the alarm for the open countdown, or cancels it when there is none. */
    static void sync(Context c, Db db) {
        try {
            set(c, db.alarmElapsed(), PendingIntent.getBroadcast(c, 1, new Intent(c, TimerAlarm.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (Exception e) { /* no alarm is not a failure: the next app start still settles the session */ }
    }

    /** at: on the elapsedRealtime clock, negative for no alarm. Exact where the phone allows it (always from Android 13, see the manifest), else within the hour. */
    private static void set(Context c, long at, PendingIntent pi) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (at < 0) am.cancel(pi);
        else if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
    }

    // ---- the 5 minute break: only its end in the preferences, never in the work log; it rings when it is over ----
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("kanban", Context.MODE_PRIVATE); }

    private static PendingIntent breakIntent(Context c) {
        return PendingIntent.getBroadcast(c, 3, new Intent(c, TimerAlarm.class).setAction(BREAK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void startBreak(Context c) {
        prefs(c).edit().putLong("breakEnd", System.currentTimeMillis() + BREAK_MS).apply();
        try { set(c, SystemClock.elapsedRealtime() + BREAK_MS, breakIntent(c)); } catch (Exception e) { /* the page still counts it down */ }
    }

    /** The break is over early: a focus was started, or the person said so. */
    static void endBreak(Context c) {
        if (!prefs(c).contains("breakEnd")) return;
        prefs(c).edit().remove("breakEnd").apply();
        try { set(c, -1, breakIntent(c)); } catch (Exception e) { /* breakOver finds nothing to say */ }
    }

    /** Seconds left, 0 when no break runs. */
    static int breakLeft(Context c) {
        long left = prefs(c).getLong("breakEnd", 0) - System.currentTimeMillis();
        return left > BREAK_MS ? 0 : (int) Math.max(0, left / 1000);
    }

    private static void breakOver(Context c) {
        if (!prefs(c).contains("breakEnd")) return; // ended meanwhile
        prefs(c).edit().remove("breakEnd").apply();
        note(c, "Break over", "Start again when you are ready.");
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Focus timer", NotificationManager.IMPORTANCE_DEFAULT));
    }

    private static void notifyDone(Context c, Db.Done d) { note(c, "Focus finished", d.title + " · " + d.activeS / 60 + " min"); }

    /** One notification at a time: the next one takes its place. */
    private static void note(Context c, String title, String text) {
        try {
            ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 2, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(1, new Notification.Builder(c, CHANNEL).setSmallIcon(c.getApplicationInfo().icon)
                    .setContentTitle(title).setContentText(text).setContentIntent(pi).setAutoCancel(true).build()); // without the notification permission Android drops it; the log is unaffected
        } catch (Exception e) { /* a missing notification never changes the log */ }
    }

    /** What the notification said is on the screen now, or a new focus runs: it goes away. */
    static void clearNote(Context c) {
        try { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(1); } catch (Exception e) { /* nothing to clear */ }
    }
}
