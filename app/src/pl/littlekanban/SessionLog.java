package pl.littlekanban;

import java.time.ZonedDateTime;
import java.util.TimeZone;

/**
 * The log of a card is drawn from its sessions (PLAN.md section 11.2), never typed into the note: one line per ended session
 * that is not "uncertain", made from stored times, so a time correction changes the line. No Android imports, so tests/run.sh tests it on a PC.
 */
final class SessionLog {
    private SessionLog() {}

    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    static final int MEMO_MAX = 200;

    /** A session has a log line when it ended and its time is settled: done (target reached) or stopped (ended early). Uncertain and open sessions have none. */
    static boolean shows(String status) { return "done".equals(status) || "stopped".equals(status); }

    /** The memo as one trimmed line cut to 200 characters; null when nothing is left. */
    static String clean(String memo) {
        if (memo == null) return null;
        String m = memo.trim().replaceAll("\\s+", " ");
        if (m.isEmpty()) return null;
        return m.length() > MEMO_MAX ? m.substring(0, MEMO_MAX).trim() : m;
    }

    /** "6 Dec 14:05 · 20 min · drafted the intro". The day and time are the start in the given zone; the length is the active time after corrections (Export.span: "under 1 min", "20 min", "1 h 5 min"). */
    static String line(long startWall, long activeS, String memo, TimeZone zone) {
        ZonedDateTime t = java.time.Instant.ofEpochMilli(startWall).atZone(zone.toZoneId());
        String s = t.getDayOfMonth() + " " + MONTHS[t.getMonthValue() - 1] + " " + (t.getHour() < 10 ? "0" : "") + t.getHour() + ":" + (t.getMinute() < 10 ? "0" : "") + t.getMinute()
                + " · " + Export.span(Math.max(0, activeS) * 1000L);
        String m = clean(memo);
        return m == null ? s : s + " · " + m;
    }

    /** The line of a session by its status: null when the session has none (uncertain, running or paused). */
    static String lineFor(String status, long startWall, long activeS, String memo, TimeZone zone) {
        return shows(status) ? line(startWall, activeS, memo, zone) : null;
    }
}
