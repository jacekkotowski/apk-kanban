package pl.littlekanban;

import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.CalendarContract;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * Starting, pausing, resuming and stopping a focus, for every caller that is not the page itself: the bridge (MainActivity) and the widget (WidgetAction)
 * both go through here, so a session is written by the same Db method and the alarm is armed or cancelled the same way. Also the calendar's busy
 * stretches (only times, never titles) and the length Start uses (WidgetModel.minutes, the same rule as the page's Start).
 */
final class Focus {
    private Focus() {}

    static boolean calPerm(Context c) { return Build.VERSION.SDK_INT < 23 || c.checkSelfPermission("android.permission.READ_CALENDAR") == PackageManager.PERMISSION_GRANTED; }
    static boolean calOn(Context c) { return c.getSharedPreferences("kanban", Context.MODE_PRIVATE).getBoolean("calFree", false) && calPerm(c); }

    /**
     * Busy stretches from `from` to `to` as (begin, end) pairs, or null when the switch is off, the permission is missing or the calendar cannot be read.
     * Left out: all-day events, events marked free, events the person declined. The projection has no title column on purpose.
     */
    static List<long[]> calendarIntervals(Context ctx, long from, long to) {
        if (!calOn(ctx)) return null;
        Cursor c = null;
        try {
            Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(b, from); ContentUris.appendId(b, to);
            c = ctx.getContentResolver().query(b.build(), new String[]{CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.AVAILABILITY, CalendarContract.Instances.SELF_ATTENDEE_STATUS}, CalendarContract.Instances.VISIBLE + " = 1", null, null); // only calendars the user has switched on
            if (c == null) return null;
            List<long[]> out = new ArrayList<>();
            while (c.moveToNext()) {
                if (c.getInt(2) == 1) continue;                                                       // all-day
                if (c.getInt(3) == CalendarContract.Events.AVAILABILITY_FREE) continue;               // marked free
                if (c.getInt(4) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue;     // declined
                out.add(new long[]{c.getLong(0), c.getLong(1)});
            }
            return out;
        } catch (SecurityException e) { return null; } catch (Exception e) { android.util.Log.e("kanban", "calendar read failed", e); return null; }
        finally { if (c != null) c.close(); }
    }

    /** Minutes of free time from now to the end of the day for the suggestion: the free stretch, or what is left of a free day, else 0. */
    static int freeMinutes(Free.State st, long now, long end) {
        return Free.FREE.equals(st.kind) ? st.minutes : Free.REST.equals(st.kind) ? (int) ((end - now) / Free.MIN) : 0;
    }

    /** The length of Start now in minutes (0 = stopwatch): the length used last, shortened to the calendar's free time when that switch is on. */
    static int startMinutes(Context c, Db db) {
        long now = System.currentTimeMillis();
        long end = Calm.dayEnd(now, TimeZone.getDefault());
        Free.State st = Free.state(calendarIntervals(c, now, end), now, end);
        return WidgetModel.minutes(db.pref("focus_last", "20"), st.kind, st.minutes, Free.suggestMinutes(freeMinutes(st, now, end)));
    }

    /** Starts a session on a card (mode countdown or stopwatch, minutes ignored for the stopwatch) and arms the alarm; returns the session id, 0 when none was started. */
    static long start(Context c, Db db, long cardId, String mode, int minutes) {
        TimerAlarm.handle(c); // a countdown that ended while the app was away is settled first
        long id = db.startSession(cardId, mode, minutes * 60L);
        if (id > 0) TimerAlarm.sync(c, db);
        return id;
    }

    /** What the widget's Start does: the same start, with the length Start would use now. */
    static long startNext(Context c, Db db, long cardId) {
        int m = startMinutes(c, db);
        long id = start(c, db, cardId, m > 0 ? "countdown" : "stopwatch", m);
        // started outside the app (the widget): the app asks for the notification permission the next time it opens
        if (id > 0) c.getSharedPreferences("kanban", Context.MODE_PRIVATE).edit().putBoolean("startedOutside", true).apply();
        return id;
    }

    static boolean pause(Context c, Db db) { boolean ok = db.pauseSession(); TimerAlarm.sync(c, db); return ok; }
    static boolean resume(Context c, Db db) { boolean ok = db.resumeSession(); TimerAlarm.sync(c, db); return ok; }
    static boolean stop(Context c, Db db) { boolean ok = db.stopSession(); TimerAlarm.sync(c, db); return ok; }
}
