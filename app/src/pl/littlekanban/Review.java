package pl.littlekanban;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * The weekly review (PLAN.md section 10.2): when the quiet line shows, and what the four pages list. No Android imports, no clock calls
 * (the moment is part of the input). The week and "finished" are the rules of Stats; Someday is the rule of Calm.
 */
final class Review {
    private Review() {}

    static final long STALE_MS = 5L * 86_400_000L;
    static final int OFF = -1;

    /** The local weekday of a moment, 0 = Sunday to 6 = Saturday. */
    static int weekday(long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(Calm.dayStart(now, tz));
        return c.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY;
    }

    /**
     * Whether the quiet line "Weekly review" shows: on the review day and the day after, when the last review is more than 5 days old
     * (0 = never), unless "Not now" was pressed today (notNowDay = the local midnight of that day, 0 = never), never when the review is off.
     */
    static boolean due(long now, TimeZone tz, int reviewDay, long last, long notNowDay) {
        if (reviewDay < 0 || reviewDay > 6) return false;
        long today = Calm.dayStart(now, tz);
        if (notNowDay == today) return false;
        int wd = weekday(now, tz);
        if (wd != reviewDay && wd != (reviewDay + 1) % 7) return false;
        return last <= 0 || now - last > STALE_MS;
    }

    /** One card in a list of the review. days = whole days waiting (-1 when unknown), reason = what it waits on (or null). */
    static final class Item {
        final long id; final String title, reason; final int days; final boolean someday;
        Item(long id, String title, String reason, int days, boolean someday) { this.id = id; this.title = title; this.reason = reason; this.days = days; this.someday = someday; }
    }
    static final class Week {
        final List<String> titles = new ArrayList<>(); // finished this week, the latest first
        long focusS;
    }
    static final class Data {
        Week week = new Week();
        final List<Item> waiting = new ArrayList<>(), doing = new ArrayList<>(), later = new ArrayList<>(), someday = new ArrayList<>();
    }

    /** Finished this week (Monday 00:00 to now) and the week's focus time, by the definitions of Stats. */
    static Week week(Stats.Input in) {
        Week w = new Week();
        long[] b = Stats.bounds(in, Stats.WEEK);
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        Map<Long, String> titles = new HashMap<>();
        for (Stats.Card c : in.cards) titles.put(c.id, c.title);
        List<Stats.Hist> done = new ArrayList<>();
        for (Stats.Hist h : hs.values()) if (Stats.finishedIn(h, b[0], b[1])) done.add(h);
        Collections.sort(done, new Comparator<Stats.Hist>() {
            @Override public int compare(Stats.Hist x, Stats.Hist y) { return x.finishedAt > y.finishedAt ? -1 : x.finishedAt < y.finishedAt ? 1 : 0; }
        });
        for (Stats.Hist h : done) w.titles.add(titles.get(h.id));
        w.focusS = Stats.compute(in, Stats.WEEK).focusS;
        return w;
    }

    /** What the pages list: Waiting with reason and days, Doing, Later (not Someday first, Someday last) and the Someday cards. Archived cards and columns are left out. */
    static Data data(Stats.Input in) {
        Data d = new Data();
        d.week = week(in);
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        Map<Long, Long> last = new HashMap<>();
        for (Stats.Ev e : in.events) { Long o = last.get(e.card); if (o == null || e.at > o) last.put(e.card, e.at); }
        List<Stats.Col> cols = new ArrayList<>();
        for (Stats.Col c : in.cols) if (!c.archived) cols.add(c);
        Collections.sort(cols, new Comparator<Stats.Col>() {
            @Override public int compare(Stats.Col a, Stats.Col b) { return a.ord < b.ord ? -1 : a.ord > b.ord ? 1 : 0; }
        });
        for (Stats.Col col : cols) {
            List<Stats.Card> cs = new ArrayList<>();
            for (Stats.Card k : in.cards) if (!k.archived && k.col == col.id) cs.add(k);
            Collections.sort(cs, new Comparator<Stats.Card>() {
                @Override public int compare(Stats.Card a, Stats.Card b) { return a.rank < b.rank ? -1 : a.rank > b.rank ? 1 : 0; }
            });
            for (Stats.Card k : cs) {
                Stats.Hist h = hs.get(k.id);
                if ("blocked".equals(col.role)) {
                    int days = h != null && h.blockedSince != null ? (int) Math.max(0, (in.now - h.blockedSince) / 86_400_000L) : -1;
                    d.waiting.add(new Item(k.id, k.title, h != null ? h.reason : null, days, false));
                } else if ("active".equals(col.role)) {
                    d.doing.add(new Item(k.id, k.title, null, -1, false));
                } else if ("backlog".equals(col.role)) {
                    Long l = last.get(k.id);
                    boolean some = Calm.someday(col.role, l != null ? l : k.created, in.now);
                    (some ? d.someday : d.later).add(new Item(k.id, k.title, null, -1, some));
                }
            }
        }
        d.later.addAll(d.someday); // the pick list: Someday cards last
        return d;
    }
}
