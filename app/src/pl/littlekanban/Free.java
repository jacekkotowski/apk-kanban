package pl.littlekanban;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Free time between calendar events (PLAN.md section 10.2). Only times come in, never titles. Plain milliseconds;
 * where a day starts and ends comes from the caller (see Calm.dayEnd). No Android imports, so tests/run.sh tests it on a PC.
 */
final class Free {
    private Free() {}

    static final long MIN = 60_000L, QUARTER = 15 * MIN, SLOT = 25 * MIN;
    static final String BUSY = "busy", FREE = "free", REST = "rest", NONE = "none";

    /** Where the person is: BUSY until `until`; FREE until `until` (`minutes` from now); REST free for the rest of the day; NONE no data (no calendar). */
    static final class State {
        final String kind; final long until; final int minutes;
        State(String kind, long until, int minutes) { this.kind = kind; this.until = until; this.minutes = minutes; }
    }

    /** Overlapping, touching and nested intervals become one stretch each, in time order. Empty or reversed ones are dropped. */
    static List<long[]> merge(List<long[]> in) {
        List<long[]> s = new ArrayList<>();
        if (in != null) for (long[] i : in) if (i != null && i.length >= 2 && i[1] > i[0]) s.add(new long[]{i[0], i[1]});
        Collections.sort(s, new Comparator<long[]>() { public int compare(long[] a, long[] b) { return Long.compare(a[0], b[0]); } });
        List<long[]> out = new ArrayList<>();
        for (long[] i : s) {
            long[] last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && i[0] <= last[1]) last[1] = Math.max(last[1], i[1]); else out.add(i);
        }
        return out;
    }

    /** Busy now (an event that began earlier and still runs counts), free until the next event, free for the rest of the day, or no data (intervals null). */
    static State state(List<long[]> intervals, long now, long dayEnd) {
        if (intervals == null) return new State(NONE, 0, 0);
        for (long[] i : merge(intervals)) {
            if (i[1] <= now) continue;
            if (i[0] <= now) return new State(BUSY, i[1], 0);
            if (i[0] >= dayEnd) break;
            return new State(FREE, i[0], (int) ((i[0] - now) / MIN));
        }
        return new State(REST, dayEnd, 0);
    }

    /** The largest of 50, 25 and 10 minutes that fits in the free time minus 5 minutes, else 10. */
    static int suggestMinutes(int freeMin) {
        if (freeMin - 5 >= 50) return 50;
        if (freeMin - 5 >= 25) return 25;
        return 10;
    }

    /** The next quarter hour after now, moved on past events to the first gap of 25 minutes before the day ends; else tomorrow's morning (tomorrow9). intervals may be null (no calendar). */
    static long suggestStart(List<long[]> intervals, long now, long dayEnd, long tomorrow9) {
        long t = quarterAfter(now);
        for (long[] i : merge(intervals)) {
            if (i[1] <= t) continue;
            if (i[0] >= t + SLOT) break;
            t = quarterAfter(i[1] - 1); // the first quarter hour at or after the end of the event
        }
        return t + SLOT <= dayEnd ? t : tomorrow9;
    }

    /** The first quarter hour (on the clock, from the epoch: every real time zone is a multiple of 15 minutes) strictly after t. */
    static long quarterAfter(long t) { return (Math.floorDiv(t, QUARTER) + 1) * QUARTER; }
}
