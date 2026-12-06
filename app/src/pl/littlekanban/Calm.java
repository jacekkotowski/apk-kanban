package pl.littlekanban;

import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Small rules of the calm "Doing" design (PLAN.md section 5b). No Android imports, so tests/run.sh tests them on a PC.
 */
final class Calm {
    private Calm() {}

    /** A Later card with no event for this long is shown folded as "Someday" (a view only, nothing is moved). */
    static final long SOMEDAY_MS = 30L * 86_400_000L;

    /**
     * The new default name for a column whose name is EXACTLY an old default (case and spaces included), else null.
     * A name the user changed, even by one letter, is never touched. The role plays no part: behaviour reads roles, names are only words.
     */
    static String renamed(String name) {
        if ("Backlog".equals(name)) return "Later";
        if ("Do Now".equals(name)) return "Doing";
        if ("Blocked".equals(name)) return "Waiting";
        if ("Done".equals(name)) return "Finished";
        return null;
    }

    /** True for a card of a backlog column whose last event (or creation) is at least 30 days before now. */
    static boolean someday(String role, long lastEvent, long now) {
        return "backlog".equals(role) && lastEvent > 0 && now - lastEvent >= SOMEDAY_MS;
    }

    /** Local midnight at or before this moment, in that time zone (the start of "today"). */
    static long dayStart(long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** Local midnight after this moment (the end of "today"); 23 or 25 hour days at a clock change are handled by the calendar. */
    static long dayEnd(long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(dayStart(now, tz));
        c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    /** A session counts when it has ended and is not "uncertain", or when it is open (running or paused). Stopped early counts; an uncertain one counts once the user kept or corrected it (it is then "stopped"). */
    static boolean counts(String status) {
        return "done".equals(status) || "stopped".equals(status) || "active".equals(status) || "paused".equals(status);
    }

    /**
     * {sessions, seconds} of a card and all its steps at any depth. own maps a card id to {sessions, seconds} of its own counted
     * sessions (seconds only from ended ones: an open session has no settled time yet). A card with no entry has none.
     */
    static long[] sessionSums(List<Family.Node> nodes, Map<Long, long[]> own, long id) {
        long n = 0, secs = 0;
        long[] o = own.get(id);
        if (o != null) { n += o[0]; secs += o[1]; }
        for (long d : Family.descendants(nodes, id)) { o = own.get(d); if (o != null) { n += o[0]; secs += o[1]; } }
        return new long[]{n, secs};
    }
}
