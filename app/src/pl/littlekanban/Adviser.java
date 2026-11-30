package pl.littlekanban;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The quiet adviser (PLAN.md section 7): local, deterministic, no notifications, no automatic moves. At most ONE note at a time.
 * Each (rule, card) is shown once until the card's state changes: a dismissal stores the state it was made in (the "sig"), and the
 * note stays away while that state is the same. Rule 1 is once a day (its state is the day). The wording is the page's.
 * No Android imports, so tests/run.sh tests it on a PC.
 */
final class Adviser {
    private Adviser() {}

    static final long WAITING_MS = 7L * 86_400_000L;
    static final int SESSIONS = 3, DAYS = 2, MIN_CYCLES = 5;

    /** rule 1 to 5, the card it is about (0 for rule 1), the key and state for a dismissal, and what the card waits on (rule 3). */
    static final class Note {
        final int rule; final long card; final String key, sig, reason;
        Note(int rule, long card, String key, String sig, String reason) { this.rule = rule; this.card = card; this.key = key; this.sig = sig; this.reason = reason; }
    }

    private static String key(int rule, long card) { return "adv:" + rule + ":" + card; }

    private static boolean quiet(Map<String, String> dismissed, String key, String sig) { return sig.equals(dismissed.get(key)); }

    /** The one note to show, or null. dismissed maps a key to the state it was dismissed in. Priority: 5, 3, 2, 4, 1 (finishing, then what is stuck, then the limit). */
    static Note pick(Stats.Input in, Map<String, String> dismissed) {
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        List<Stats.Card> live = new ArrayList<>();
        for (Stats.Card c : in.cards) if (!c.archived) live.add(c);
        Set<Long> activeCols = new HashSet<>();
        for (Stats.Col c : in.cols) if ("active".equals(c.role) && !c.archived) activeCols.add(c.id);
        List<Stats.Card> doing = new ArrayList<>();
        for (Stats.Card c : live) if (activeCols.contains(hs.get(c.id).col)) doing.add(c);
        Collections.sort(doing, new Comparator<Stats.Card>() {
            @Override public int compare(Stats.Card a, Stats.Card b) { return a.rank < b.rank ? -1 : a.rank > b.rank ? 1 : 0; }
        });

        // 5. every step finished: offer to finish the parent (the same rule as the note after a finishing move: Family)
        List<Family.Node> nodes = new ArrayList<>();
        for (Stats.Card c : live) nodes.add(new Family.Node(c.id, c.parent, "done".equals(hs.get(c.id).role)));
        for (Stats.Card c : doing) {
            int[] p = Family.progress(nodes, c.id);
            if (p[1] > 0 && p[0] == p[1] && !"done".equals(hs.get(c.id).role)) {
                Note n = new Note(5, c.id, key(5, c.id), "" + p[0], null);
                if (!quiet(dismissed, n.key, n.sig)) return n;
            }
        }

        // 3. a card in Waiting for 7 days (the longest wait first)
        List<Stats.Hist> waiting = new ArrayList<>();
        for (Stats.Card c : live) { Stats.Hist h = hs.get(c.id); if ("blocked".equals(h.role) && h.blockedSince != null && in.now - h.blockedSince >= WAITING_MS) waiting.add(h); }
        Collections.sort(waiting, new Comparator<Stats.Hist>() {
            @Override public int compare(Stats.Hist a, Stats.Hist b) { return a.blockedSince < b.blockedSince ? -1 : a.blockedSince > b.blockedSince ? 1 : 0; }
        });
        for (Stats.Hist h : waiting) {
            Note n = new Note(3, h.id, key(3, h.id), "" + h.blockedSince, h.reason);
            if (!quiet(dismissed, n.key, n.sig)) return n;
        }

        // 2. three or more focus sessions on one open leaf, on two or more days
        Map<Long, Integer> count = new HashMap<>();
        Map<Long, Set<Long>> days = new HashMap<>();
        for (Stats.Sess s : in.sessions) {
            if (!"done".equals(s.status) && !"stopped".equals(s.status)) continue;
            count.put(s.card, (count.containsKey(s.card) ? count.get(s.card) : 0) + 1);
            Set<Long> d = days.get(s.card);
            if (d == null) { d = new HashSet<>(); days.put(s.card, d); }
            d.add(Calm.dayStart(s.startedWall, in.tz));
        }
        for (Stats.Card c : live) {
            Stats.Hist h = hs.get(c.id);
            if (!h.leaf || !("active".equals(h.role) || "blocked".equals(h.role))) continue;
            Integer n = count.get(c.id);
            if (n == null || n < SESSIONS || days.get(c.id).size() < DAYS) continue;
            Note note = new Note(2, c.id, key(2, c.id), "" + n, null);
            if (!quiet(dismissed, note.key, note.sig)) return note;
        }

        // 4. an open leaf older than the 85th percentile of the cycle times so far (needs 5 of them)
        List<Long> cyc = Stats.allCycles(in);
        if (cyc.size() >= MIN_CYCLES) {
            long p85 = Stats.percentile(cyc, 85);
            List<Stats.Hist> old = new ArrayList<>();
            for (Stats.Card c : live) {
                Stats.Hist h = hs.get(c.id);
                if (h.leaf && h.startedAt != null && ("active".equals(h.role) || "blocked".equals(h.role)) && in.now - h.startedAt > p85) old.add(h);
            }
            Collections.sort(old, new Comparator<Stats.Hist>() {
                @Override public int compare(Stats.Hist a, Stats.Hist b) { return a.startedAt < b.startedAt ? -1 : a.startedAt > b.startedAt ? 1 : 0; }
            });
            for (Stats.Hist h : old) {
                Note n = new Note(4, h.id, key(4, h.id), "" + h.moveAt, null);
                if (!quiet(dismissed, n.key, n.sig)) return n;
            }
        }

        // 1. Doing is over its limit: once a day
        for (Stats.Col col : in.cols) {
            if (!"active".equals(col.role) || col.archived || col.wip <= 0) continue;
            int n = 0;
            for (Stats.Card c : doing) if (hs.get(c.id).col == col.id) n++;
            if (n > col.wip) {
                Note note = new Note(1, 0, key(1, 0), "" + Calm.dayStart(in.now, in.tz), null);
                if (!quiet(dismissed, note.key, note.sig)) return note;
            }
        }
        return null;
    }
}
