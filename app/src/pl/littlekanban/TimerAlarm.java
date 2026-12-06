package pl.littlekanban;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * The alarm of a focus countdown and its "Focus finished" notification (PLAN.md section 5). An inexact alarm that may run in
 * idle (setAndAllowWhileIdle): no exact-alarm permission, no foreground service, no boot receiver. The alarm is lost at a
 * reboot; the next app start settles the session from the clocks (Timer), so nothing depends on the alarm for the log.
 */
public class TimerAlarm extends BroadcastReceiver {
    static final String CHANNEL = "focus_timer";

    @Override public void onReceive(Context c, Intent i) { handle(c); }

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
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, TimerAlarm.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            long at = db.alarmElapsed();
            if (at < 0) am.cancel(pi);
            else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
        } catch (Exception e) { /* no alarm is not a failure: the next app start still settles the session */ }
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Focus timer", NotificationManager.IMPORTANCE_DEFAULT));
    }

    private static void notifyDone(Context c, Db.Done d) {
        try {
            ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 2, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(c, CHANNEL).setSmallIcon(c.getApplicationInfo().icon)
                    .setContentTitle("Focus finished").setContentText(d.title + " · " + d.activeS / 60 + " min")
                    .setContentIntent(pi).setAutoCancel(true).build();
            nm.notify(1, n); // without the notification permission Android drops it; the log is unaffected
        } catch (Exception e) { /* a missing notification never changes the log */ }
    }
}
