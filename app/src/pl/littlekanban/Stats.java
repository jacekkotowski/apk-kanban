package pl.littlekanban;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Statistics (PLAN.md section 7). Plain rows in, plain numbers out: no Android imports, no clock calls (the moment is part of the input),
 * so tests/run.sh checks every definition against a hand-made history. Db only reads the rows; the page only shows the numbers.
 *
 * Rule that decides every doubt: a number is never invented. A card's history is rebuilt from its events only; a column's role is the
 * role it has today (historic roles are not stored); a figure that cannot be known is left out (null / -1), not guessed.
 */
final class Stats {
    private Stats() {}

    static final int TODAY = 0, WEEK = 1, MONTH = 2, ALL = 3;
    /** With fewer finished cards than this a median or percentile is not shown, only "n = 2". */
    static final int MIN_N = 3;
    private static final long FAR = Long.MAX_VALUE / 4;

    // ---------- plain rows ----------
    static final class Col {
        final long id; final String name, role; final int ord, wip; final boolean archived; // wip 0 = no limit
        Col(long id, String name, String role, int ord, int wip, boolean archived) { this.id = id; this.name = name; this.role = role; this.ord = ord; this.wip = wip; this.archived = archived; }
    }
    static final class Fam {
        final long id; final String name;
        Fam(long id, String name) { this.id = id; this.name = name; }
    }
    static final class Card {
        final long id, created, col; final Long parent, family; final boolean archived; final int rank; final String title, note, next;
        String due; // the deadline as an ISO day, or null
        Card(long id, Long parent, Long family, long created, boolean archived, long col, int rank, String title, String note, String next) {
            this.id = id; this.parent = parent; this.family = family; this.created = created; this.archived = archived; this.col = col; this.rank = rank;
            this.title = title; this.note = note; this.next = next;
        }
    }
    /** One row of card_events in the order of their ids. to = the column the card entered (create, move, undo). */
    static final class Ev {
        final long id, card, at; final String type, info; final Long to, from; final Integer fromRank, toRank;
        Ev(long id, long card, long at, String type, Long to, String info) { this(id, card, at, type, null, to, null, null, info); }
        Ev(long id, long card, long at, String type, Long from, Long to, Integer fromRank, Integer toRank, String info) {
            this.id = id; this.card = card; this.at = at; this.type = type; this.from = from; this.to = to; this.fromRank = fromRank; this.toRank = toRank; this.info = info;
        }
    }
    static final class Sess {
        final long id, card, plannedS, activeS, startedWall, endedWall; final String mode, status, memo; // endedWall 0 = none; memo null = none
        Sess(long id, long card, String mode, long plannedS, String status, long activeS, long startedWall, long endedWall) { this(id, card, mode, plannedS, status, activeS, startedWall, endedWall, null); }
        Sess(long id, long card, String mode, long plannedS, String status, long activeS, long startedWall, long endedWall, String memo) {
            this.memo = memo; this.id = id; this.card = card; this.mode = mode; this.plannedS = plannedS; this.status = status; this.activeS = activeS; this.startedWall = startedWall; this.endedWall = endedWall;
        }
    }
    static final class Iv {
        final long id, session, start, end;
        Iv(long id, long session, long start, long end) { this.id = id; this.session = session; this.start = start; this.end = end; }
    }
    static final class Corr {
        final long session, oldS, newS;
        Corr(long session, long oldS, long newS) { this.session = session; this.oldS = oldS; this.newS = newS; }
    }
    static final class Input {
        final List<Col> cols = new ArrayList<>();
        final List<Fam> fams = new ArrayList<>();
        final List<Card> cards = new ArrayList<>();
        final List<Ev> events = new ArrayList<>();
        final List<Sess> sessions = new ArrayList<>();
        final List<Iv> intervals = new ArrayList<>();
        final List<Corr> corrections = new ArrayList<>();
        long now;
        TimeZone tz = TimeZone.getDefault();
        Input(long now, TimeZone tz) { this.now = now; this.tz = tz; }
    }

    // ---------- results ----------
    static final class FamRow {
        long id; String name; // id 0 = "No family"
        long focusS, waitMs;
        int finished, total;          // progress now: finished leaves / all leaves (archived unfinished left out)
        int cycleN; long cycleMedianMs = -1;
    }
    static final class Result {
        long from, to;
        long focusS;
        int finished, wip, waitingNow;
        int cycleN; long cycleMedianMs = -1, cycleP85Ms = -1;
        int leadN; long leadMedianMs = -1;
        int ageN; long ageOldestMs = -1, ageMedianMs = -1;
        double flow = -1; int flowN;
        int sessFull, sessShorter, sessStopwatch;
        long[] dayStarts, daily;      // seconds of focus per local day (Week and Month only, else null)
        final List<FamRow> fams = new ArrayList<>();
    }

    // ---------- one card's rebuilt history ----------
    static final class Hist {
        final long id, created; final Long parent, family; final boolean archived;
        boolean leaf, present;
        long col = -1; String role;
        Long startedAt, finishedAt, blockedSince;
        long moveAt; String reason;
        final List<long[]> waits = new ArrayList<>();
        Hist(Card c) { id = c.id; created = c.created; parent = c.parent; family = c.family; archived = c.archived; }
    }

    static boolean is(String role, String want) { return want.equals(role); }

    /** Rebuilds every card's history from its events, in time order. Events after now are ignored. */
    static Map<Long, Hist> replay(Input in) {
        Map<Long, String> roles = new HashMap<>();
        for (Col c : in.cols) roles.put(c.id, c.role);
        Set<Long> parents = new HashSet<>();
        for (Card c : in.cards) if (c.parent != null) parents.add(c.parent);
        Map<Long, Hist> m = new LinkedHashMap<>();
        for (Card c : in.cards) { Hist h = new Hist(c); h.leaf = !parents.contains(c.id); m.put(c.id, h); }
        List<Ev> evs = new ArrayList<>();
        for (Ev e : in.events) if (e.at <= in.now) evs.add(e);
        Collections.sort(evs, new Comparator<Ev>() { // stable: events of the same moment keep the order of their ids
            @Override public int compare(Ev a, Ev b) { return a.at < b.at ? -1 : a.at > b.at ? 1 : 0; }
        });
        for (Ev e : evs) {
            Hist h = m.get(e.card);
            if (h == null) continue;
            if (("create".equals(e.type) || "move".equals(e.type) || "undo".equals(e.type)) && e.to != null) {
                String nr = roles.get(e.to), or = h.col >= 0 ? roles.get(h.col) : null;
                boolean wasDone = is(or, "done"), nowDone = is(nr, "done"), nowBlocked = is(nr, "blocked");
                if (h.blockedSince != null && !nowBlocked) { h.waits.add(new long[]{h.blockedSince, e.at}); h.blockedSince = null; }
                if (nowBlocked && h.blockedSince == null) h.blockedSince = e.at;
                if (Flow.startsWork(nr) && h.startedAt == null) h.startedAt = e.at;
                if (nowDone && !wasDone) h.finishedAt = e.at;
                else if (!nowDone) h.finishedAt = null;
                h.col = e.to; h.present = true; h.moveAt = e.at;
                h.reason = nowBlocked && e.info != null && !e.info.isEmpty() ? e.info : null;
            } else if ("archive".equals(e.type)) {
                if (h.blockedSince != null) { h.waits.add(new long[]{h.blockedSince, e.at}); h.blockedSince = null; }
                h.present = false;
            }
        }
        for (Card c : in.cards) {
            Hist h = m.get(c.id);
            if (h.col < 0) { h.col = c.col; h.present = !c.archived; } // a card with no events: only today's column is known
            h.role = roles.get(h.col);
        }
        return m;
    }

    /** True when this card is an action (a leaf) whose last finish is inside [from, to): the one rule of "finished" used by the numbers and by the weekly review. */
    static boolean finishedIn(Hist h, long from, long to) { return h.leaf && h.finishedAt != null && h.finishedAt >= from && h.finishedAt < to; }

    /** Milliseconds a card spent in a blocked column inside [from, to). */
    static long waitMs(Hist h, long from, long to, long now) {
        long s = 0;
        for (long[] w : h.waits) s += Timer.clipMs(w[0], w[1], from, to);
        if (h.blockedSince != null) s += Timer.clipMs(h.blockedSince, now, from, to);
        return s;
    }

    // ---------- periods ----------
    /** [from, to) of a period in the zone of the input. All starts at the first event. */
    static long[] bounds(Input in, int period) {
        long now = in.now;
        long ds = Calm.dayStart(now, in.tz);
        Calendar c = Calendar.getInstance(in.tz);
        c.setTimeInMillis(ds);
        switch (period) {
            case WEEK: {
                int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday = 0
                c.add(Calendar.DAY_OF_MONTH, -back);
                long from = c.getTimeInMillis();
                c.add(Calendar.DAY_OF_MONTH, 7);
                return new long[]{from, c.getTimeInMillis()};
            }
            case MONTH: {
                c.set(Calendar.DAY_OF_MONTH, 1);
                long from = c.getTimeInMillis();
                c.add(Calendar.MONTH, 1);
                return new long[]{from, c.getTimeInMillis()};
            }
            case ALL: {
                long first = now;
                for (Ev e : in.events) if (e.at <= now && e.at < first) first = e.at;
                return new long[]{first, Calm.dayEnd(now, in.tz)};
            }
            default:
                return new long[]{ds, Calm.dayEnd(now, in.tz)};
        }
    }

    // ---------- focus time ----------
    /** When a session ended: its end, else its last interval, else its start. */
    private static Map<Long, Long> sessionEnds(Input in) {
        Map<Long, Long> end = new HashMap<>();
        for (Sess s : in.sessions) end.put(s.id, s.endedWall > 0 ? s.endedWall : s.startedWall);
        Map<Long, Long> lastIv = new HashMap<>();
        for (Iv v : in.intervals) { Long o = lastIv.get(v.session); if (o == null || v.end > o) lastIv.put(v.session, v.end); }
        for (Sess s : in.sessions) if (s.endedWall <= 0 && lastIv.containsKey(s.id)) end.put(s.id, lastIv.get(s.id));
        return end;
    }

    /**
     * Focus milliseconds per card inside [from, to): the work intervals clipped to the window, from sessions that are not uncertain,
     * plus each session's corrections (new minus old) placed at the moment the session ended. An uncertain session counts nothing
     * until the user kept or corrected it (that makes it "stopped"). Sessions of cards that are not in the input count under card 0.
     */
    static Map<Long, Long> focusMs(Input in, long from, long to) {
        Map<Long, Sess> ss = new HashMap<>();
        for (Sess s : in.sessions) if (!"uncertain".equals(s.status)) ss.put(s.id, s);
        Map<Long, Long> out = new HashMap<>();
        for (Iv v : in.intervals) {
            Sess s = ss.get(v.session);
            if (s == null || v.start > in.now) continue;
            long ms = Timer.clipMs(v.start, Math.min(v.end, in.now), from, to);
            if (ms > 0) out.put(s.card, (out.containsKey(s.card) ? out.get(s.card) : 0L) + ms);
        }
        Map<Long, Long> ends = sessionEnds(in);
        for (Corr c : in.corrections) {
            Sess s = ss.get(c.session);
            if (s == null) continue;
            long at = ends.get(s.id);
            if (at >= from && at < to && at <= in.now) out.put(s.card, (out.containsKey(s.card) ? out.get(s.card) : 0L) + (c.newS - c.oldS) * 1000L);
        }
        return out;
    }

    private static long sum(Map<Long, Long> m) { long t = 0; for (long v : m.values()) t += v; return t; }

    // ---------- median and percentile ----------
    /** Median of a list; the mean of the two middle values (rounded down) when the count is even; -1 for an empty list. */
    static long median(List<Long> v) {
        if (v.isEmpty()) return -1;
        List<Long> s = new ArrayList<>(v);
        Collections.sort(s);
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }

    /** Nearest-rank percentile (0 &lt; p &le; 100): the value at rank ceil(p/100 * n); -1 for an empty list. */
    static long percentile(List<Long> v, int p) {
        if (v.isEmpty()) return -1;
        List<Long> s = new ArrayList<>(v);
        Collections.sort(s);
        int rank = (int) Math.ceil(p / 100.0 * s.size() - 1e-9);
        return s.get(Math.max(1, Math.min(s.size(), rank)) - 1);
    }

    /** Cycle times (ms) of the leaves finished in [from, to) that had a start. */
    static List<Long> cycles(Map<Long, Hist> hs, long from, long to) {
        List<Long> out = new ArrayList<>();
        for (Hist h : hs.values()) {
            if (!h.leaf || h.finishedAt == null || h.finishedAt < from || h.finishedAt >= to || h.startedAt == null || h.finishedAt < h.startedAt) continue;
            out.add(h.finishedAt - h.startedAt);
        }
        return out;
    }

    // ---------- the whole result ----------
    static Result compute(Input in, int period) {
        Map<Long, Hist> hs = replay(in);
        long[] b = bounds(in, period);
        Result r = new Result();
        r.from = b[0]; r.to = b[1];
        Map<Long, Long> focus = focusMs(in, r.from, r.to);
        r.focusS = Math.max(0, sum(focus) / 1000);

        List<Long> cyc = new ArrayList<>(), lead = new ArrayList<>(), ages = new ArrayList<>();
        Set<Long> finishedCards = new HashSet<>();
        double cycSumMs = 0;
        for (Hist h : hs.values()) {
            if (!h.leaf) continue; // a parent is never an action
            if (finishedIn(h, r.from, r.to)) {
                r.finished++;
                lead.add(h.finishedAt - h.created);
                if (h.startedAt != null && h.finishedAt >= h.startedAt) { cyc.add(h.finishedAt - h.startedAt); finishedCards.add(h.id); cycSumMs += h.finishedAt - h.startedAt; }
            }
            if (!h.archived && ("active".equals(h.role) || "blocked".equals(h.role))) {
                r.wip++;
                if ("blocked".equals(h.role)) r.waitingNow++;
                if (h.startedAt != null) ages.add(in.now - h.startedAt);
            }
        }
        r.cycleN = cyc.size();
        if (cyc.size() >= MIN_N) { r.cycleMedianMs = median(cyc); r.cycleP85Ms = percentile(cyc, 85); }
        r.leadN = lead.size();
        if (lead.size() >= MIN_N) r.leadMedianMs = median(lead);
        r.ageN = ages.size();
        if (!ages.isEmpty()) r.ageOldestMs = Collections.max(ages);
        if (ages.size() >= MIN_N) r.ageMedianMs = median(ages);
        if (!finishedCards.isEmpty() && cycSumMs > 0) {
            Map<Long, Long> all = focusMs(in, 0, FAR);
            long f = 0;
            for (long id : finishedCards) if (all.containsKey(id)) f += all.get(id);
            r.flow = f / cycSumMs; r.flowN = finishedCards.size();
        }

        // sessions that ended in the period: full (a countdown that reached its target), shorter (a countdown stopped early), stopwatch
        Map<Long, Long> ends = sessionEnds(in);
        for (Sess s : in.sessions) {
            if (!"done".equals(s.status) && !"stopped".equals(s.status)) continue;
            long e = ends.get(s.id);
            if (e < r.from || e >= r.to || e > in.now) continue;
            if (!"countdown".equals(s.mode)) r.sessStopwatch++;
            else if ("done".equals(s.status)) r.sessFull++;
            else r.sessShorter++;
        }

        if (period == WEEK || period == MONTH) {
            List<long[]> days = new ArrayList<>();
            for (long s = r.from; s < r.to; ) { long e = Calm.dayEnd(s, in.tz); days.add(new long[]{s, e}); s = e; }
            r.dayStarts = new long[days.size()]; r.daily = new long[days.size()];
            for (int i = 0; i < days.size(); i++) {
                r.dayStarts[i] = days.get(i)[0];
                r.daily[i] = Math.max(0, sum(focusMs(in, days.get(i)[0], days.get(i)[1])) / 1000);
            }
        }

        // by family; family 0 = cards without one
        Map<Long, FamRow> rows = new LinkedHashMap<>();
        Map<Long, Card> cardById = new HashMap<>();
        for (Card c : in.cards) cardById.put(c.id, c);
        for (Fam f : in.fams) { FamRow fr = new FamRow(); fr.id = f.id; fr.name = f.name == null ? "" : f.name; rows.put(f.id, fr); }
        FamRow none = new FamRow(); none.id = 0; none.name = "No family"; rows.put(0L, none);
        Map<Long, List<Long>> famCycles = new HashMap<>();
        for (Hist h : hs.values()) {
            long fid = h.family == null || !rows.containsKey(h.family) ? 0 : h.family;
            FamRow fr = rows.get(fid);
            if (!h.leaf) continue;
            fr.waitMs += waitMs(h, r.from, r.to, in.now);
            if (h.archived && h.finishedAt == null) continue; // an archived unfinished step is left out of the progress
            fr.total++;
            if (h.finishedAt != null) {
                fr.finished++;
                if (h.finishedAt >= r.from && h.finishedAt < r.to && h.startedAt != null && h.finishedAt >= h.startedAt) {
                    List<Long> l = famCycles.get(fid);
                    if (l == null) { l = new ArrayList<>(); famCycles.put(fid, l); }
                    l.add(h.finishedAt - h.startedAt);
                }
            }
        }
        for (Map.Entry<Long, Long> e : focus.entrySet()) {
            Card c = cardById.get(e.getKey());
            long fid = c == null || c.family == null || !rows.containsKey(c.family) ? 0 : c.family;
            rows.get(fid).focusS += e.getValue();
        }
        for (FamRow fr : rows.values()) {
            fr.focusS = Math.max(0, fr.focusS / 1000);
            List<Long> l = famCycles.get(fr.id);
            fr.cycleN = l == null ? 0 : l.size();
            if (l != null && l.size() >= MIN_N) fr.cycleMedianMs = median(l);
        }
        List<FamRow> list = new ArrayList<>();
        for (FamRow fr : rows.values()) if (fr.id != 0 && (fr.total > 0 || fr.focusS > 0 || fr.waitMs > 0)) list.add(fr);
        Collections.sort(list, new Comparator<FamRow>() { // most focus first; ties keep creation order
            @Override public int compare(FamRow a, FamRow b2) { return a.focusS > b2.focusS ? -1 : a.focusS < b2.focusS ? 1 : 0; }
        });
        r.fams.addAll(list);
        if (none.total > 0 || none.focusS > 0 || none.waitMs > 0) r.fams.add(none);
        return r;
    }

    /** All the cycle times (ms) ever measured: the base of the "open a while" rule. */
    static List<Long> allCycles(Input in) { return cycles(replay(in), 0, FAR); }
}
