package pl.littlekanban;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Save and clear (PLAN.md 25): which finished cards may leave the board together, and the Markdown file they are written to first.
 * Plain rows in (Stats.Input), no Android imports. Db.clearFinished archives exactly the cards this class picked, after the file is saved.
 */
final class Clear {
    private Clear() {}

    /** Before this moment a finish is "older than a week": the start of the day seven days ago. */
    static long weekAgo(long now, java.util.TimeZone tz) { return Calm.dayStart(now - 7 * 86_400_000L, tz); }

    /**
     * The finished cards that may go, the latest finished first. before: only cards finished before this moment; Long.MAX_VALUE takes them all.
     * A card with steps goes only as a whole: when one of them is still open, too recent, or has a focus that runs or waits for its time to be
     * corrected, all of them stay, so "2/5" on a card still on the board never changes. A card whose finish is not known goes only with "all".
     */
    static List<Long> pick(Stats.Input in, long before) {
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        Set<Long> doneCols = new HashSet<>(), busy = new HashSet<>(), ok = new HashSet<>(), live = new HashSet<>();
        for (Stats.Col c : in.cols) if ("done".equals(c.role) && !c.archived) doneCols.add(c.id);
        for (Stats.Sess s : in.sessions) if (!SessionLog.shows(s.status)) busy.add(s.card);
        List<Family.Node> nodes = new ArrayList<>();
        for (Stats.Card c : in.cards) {
            if (c.archived) continue;
            boolean fin = doneCols.contains(c.col);
            live.add(c.id);
            nodes.add(new Family.Node(c.id, c.parent, fin));
            Long at = hs.get(c.id).finishedAt;
            if (fin && !busy.contains(c.id) && (before == Long.MAX_VALUE || at != null && at < before)) ok.add(c.id);
        }
        List<Long> out = new ArrayList<>();
        for (Family.Node n : nodes) {
            if (n.parent != null && live.contains(n.parent)) continue; // not the top card: it is looked at with its parent
            List<Long> tree = Family.descendants(nodes, n.id);
            tree.add(0, n.id);
            if (ok.containsAll(tree)) out.addAll(tree);
        }
        final Map<Long, Long> at = new HashMap<>();
        for (long id : out) { Long f = hs.get(id).finishedAt; at.put(id, f == null ? 0L : f); }
        Collections.sort(out, new Comparator<Long>() { // stable: a parent stays before its steps when they were finished at the same moment
            @Override public int compare(Long a, Long b) { return Long.compare(at.get(b), at.get(a)); }
        });
        return out;
    }

    static String fileName(long now, java.util.TimeZone tz) { return Instant.ofEpochMilli(now).atZone(tz.toZoneId()).toLocalDate() + " Finished cards.md"; }

    /** The file: one section for each day something was finished, the latest first; under each card everything its panel shows (Export.details). */
    static String markdown(Stats.Input in, List<Long> ids, String appVersion) {
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        Map<Long, Stats.Card> by = new HashMap<>();
        for (Stats.Card c : in.cards) by.put(c.id, c);
        StringBuilder b = new StringBuilder("# Finished cards\n\n");
        b.append(ids.size()).append(ids.size() == 1 ? " card" : " cards").append(", saved ").append(Export.iso(in.now, in.tz)).append(" by Little Kanban ").append(appVersion).append(".\n");
        String day = null;
        int i = 0;
        for (long id : ids) {
            Stats.Card c = by.get(id);
            Long f = hs.get(id).finishedAt;
            String d = f == null ? "Day not known" : Export.iso(f, in.tz).substring(0, 10);
            if (!d.equals(day)) { b.append("\n## ").append(d).append("\n\n"); day = d; i = 0; }
            b.append(++i).append(". ").append(c.title).append("\n");
            if (c.parent != null && by.containsKey(c.parent)) b.append("   - Step of: ").append(by.get(c.parent).title).append("\n");
            Export.details(b, in, c);
        }
        return b.toString();
    }
}
