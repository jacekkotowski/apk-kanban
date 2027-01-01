package pl.littlekanban;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * The exports (PLAN.md section 7): a Markdown page of the board with this week's first row, and CSV files of the sessions, the work
 * intervals and the card events. Plain text out of plain rows (Stats.Input); no Android imports, so tests/run.sh checks the text.
 * CSV: UTF-8, a header row, one line per row (CRLF), times as ISO 8601 in the phone's zone with the offset (2026-11-30T14:05:09+01:00).
 */
final class Export {
    private Export() {}

    /** A moment as ISO 8601 local time with its offset, to the second; empty for 0 (no time). */
    static String iso(long ms, TimeZone tz) {
        if (ms <= 0) return "";
        ZoneId z = tz.toZoneId();
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(ms).atZone(z).truncatedTo(ChronoUnit.SECONDS));
    }

    private static String isoDay(long ms, TimeZone tz) { return Instant.ofEpochMilli(ms).atZone(tz.toZoneId()).toLocalDate().toString(); }

    // ---------- CSV ----------
    /** One cell: quoted (with doubled quotes) when it holds a comma, a quote or a line break. */
    static String cell(String s) {
        if (s == null) return "";
        if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0 && s.indexOf('\r') < 0) return s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    /**
     * A text cell that a spreadsheet could take for a formula (it starts with = + - @, a tab or a carriage return) gets a leading
     * apostrophe, so opening the file never runs anything. Only text columns go through this, never numbers (a correction of -120 s stays -120).
     */
    static String safe(String s) {
        if (s == null || s.isEmpty()) return s;
        char c = s.charAt(0);
        return (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') ? "'" + s : s;
    }

    private static void line(StringBuilder b, String... cells) {
        for (int i = 0; i < cells.length; i++) { if (i > 0) b.append(','); b.append(cell(cells[i])); }
        b.append("\r\n");
    }

    private static String n(Long v) { return v == null ? "" : "" + v; }
    private static String n(Integer v) { return v == null ? "" : "" + v; }

    private static Map<Long, String> titles(Stats.Input in) {
        Map<Long, String> m = new HashMap<>();
        for (Stats.Card c : in.cards) m.put(c.id, c.title);
        return m;
    }

    static String sessionsCsv(Stats.Input in) {
        Map<Long, String> t = titles(in);
        Map<Long, Long> corr = new HashMap<>();
        for (Stats.Corr c : in.corrections) corr.put(c.session, (corr.containsKey(c.session) ? corr.get(c.session) : 0L) + (c.newS - c.oldS));
        StringBuilder b = new StringBuilder();
        line(b, "session_id", "card_id", "card", "mode", "planned_s", "started", "ended", "active_s", "status", "correction_s", "memo");
        for (Stats.Sess s : in.sessions)
            line(b, "" + s.id, "" + s.card, safe(t.get(s.card)), safe(s.mode), s.plannedS > 0 ? "" + s.plannedS : "", iso(s.startedWall, in.tz), iso(s.endedWall, in.tz), "" + s.activeS, safe(s.status), "" + (corr.containsKey(s.id) ? corr.get(s.id) : 0L), safe(s.memo));
        return b.toString();
    }

    static String intervalsCsv(Stats.Input in) {
        Map<Long, String> t = titles(in);
        Map<Long, Long> cardOf = new HashMap<>();
        for (Stats.Sess s : in.sessions) cardOf.put(s.id, s.card);
        StringBuilder b = new StringBuilder();
        line(b, "interval_id", "session_id", "card_id", "card", "start", "end", "secs");
        for (Stats.Iv v : in.intervals) {
            Long card = cardOf.get(v.session);
            line(b, "" + v.id, "" + v.session, n(card), card == null ? "" : safe(t.get(card)), iso(v.start, in.tz), iso(v.end, in.tz), "" + (v.end - v.start) / 1000);
        }
        return b.toString();
    }

    static String eventsCsv(Stats.Input in) {
        Map<Long, String> t = titles(in), cn = new HashMap<>();
        for (Stats.Col c : in.cols) cn.put(c.id, c.name);
        StringBuilder b = new StringBuilder();
        line(b, "event_id", "card_id", "card", "at", "type", "from_column", "to_column", "from_rank", "to_rank", "info");
        for (Stats.Ev e : in.events)
            line(b, "" + e.id, "" + e.card, safe(t.get(e.card)), iso(e.at, in.tz), safe(e.type), e.from == null ? "" : safe(cn.get(e.from)), e.to == null ? "" : safe(cn.get(e.to)), n(e.fromRank), n(e.toRank), safe(e.info));
        return b.toString();
    }

    // ---------- Markdown ----------
    /** A length of time in words: "2 d 3 h", "3 h 5 min", "12 min", "under 1 min". */
    static String span(long ms) {
        long m = ms / 60_000L;
        if (m < 1) return "under 1 min";
        if (m < 60) return m + " min";
        if (m < 24 * 60) return (m / 60) + " h" + (m % 60 > 0 ? " " + (m % 60) + " min" : "");
        long h = m / 60;
        return (h / 24) + " d" + (h % 24 > 0 ? " " + (h % 24) + " h" : "");
    }

    private static String focus(long secs) { return secs <= 0 ? "0 min" : span(secs * 1000L); }

    /** The log lines of a card, newest first: ended sessions that are not uncertain (SessionLog), with their memos. */
    static List<String> logLines(Stats.Input in, long card) {
        List<Stats.Sess> ss = new ArrayList<>();
        for (Stats.Sess s : in.sessions) if (s.card == card && SessionLog.shows(s.status)) ss.add(s);
        Collections.sort(ss, new Comparator<Stats.Sess>() {
            @Override public int compare(Stats.Sess a, Stats.Sess c2) { return a.startedWall != c2.startedWall ? Long.compare(c2.startedWall, a.startedWall) : Long.compare(c2.id, a.id); }
        });
        List<String> out = new ArrayList<>();
        for (Stats.Sess s : ss) out.add(SessionLog.line(s.startedWall, s.activeS, s.memo, in.tz));
        return out;
    }

    /** Under a card's line, indented by three: its deadline, first step, note and family, then its log. */
    static void details(StringBuilder b, Stats.Input in, Stats.Card c) { head(b, in, c); log(b, in, c); }

    private static void head(StringBuilder b, Stats.Input in, Stats.Card c) {
        if (c.due != null) b.append("   - Deadline: ").append(c.due).append("\n");
        if (c.next != null && !c.next.isEmpty()) b.append("   - First step: ").append(c.next).append("\n");
        if (c.note != null && !c.note.isEmpty()) b.append("   - Note: ").append(c.note.replace("\r\n", "\n").replace("\n", "\n     ")).append("\n");
        if (c.family != null) for (Stats.Fam f : in.fams) if (f.id == c.family) b.append("   - Family: ").append(f.name == null || f.name.isEmpty() ? "?" : f.name).append("\n");
    }

    private static void log(StringBuilder b, Stats.Input in, Stats.Card c) {
        List<String> log = logLines(in, c.id);
        if (!log.isEmpty()) { b.append("   - Log:\n"); for (String l : log) b.append("     - ").append(l).append("\n"); }
    }

    /** The board, its families with their progress, and this week's first row. week = Stats.compute(in, Stats.WEEK). */
    static String markdown(Stats.Input in, Stats.Result week, String boardName, String appVersion) {
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        List<Stats.Card> live = new ArrayList<>();
        for (Stats.Card c : in.cards) if (!c.archived) live.add(c);
        List<Family.Node> nodes = new ArrayList<>();
        for (Stats.Card c : live) nodes.add(new Family.Node(c.id, c.parent, "done".equals(hs.get(c.id).role)));
        StringBuilder b = new StringBuilder();
        b.append("# ").append(boardName == null || boardName.isEmpty() ? "Little Kanban" : boardName).append("\n\n");
        b.append("Exported ").append(iso(in.now, in.tz)).append(" by Little Kanban ").append(appVersion).append(".\n\n");
        b.append("## This week (").append(isoDay(week.from, in.tz)).append(" to ").append(isoDay(week.to - 1, in.tz)).append(")\n\n");
        b.append("- Focus time: ").append(focus(week.focusS)).append("\n");
        b.append("- Finished: ").append(week.finished).append("\n");
        b.append("- Doing now: ").append(week.wip).append("\n");
        b.append("- Waiting now: ").append(week.waitingNow).append("\n");
        b.append("- Median cycle time: ").append(week.cycleMedianMs >= 0 ? span(week.cycleMedianMs) + " (n = " + week.cycleN + ")" : "n = " + week.cycleN).append("\n\n");
        List<Stats.Col> cols = new ArrayList<>();
        for (Stats.Col c : in.cols) if (!c.archived) cols.add(c);
        Collections.sort(cols, new Comparator<Stats.Col>() {
            @Override public int compare(Stats.Col a, Stats.Col c2) { return a.ord < c2.ord ? -1 : a.ord > c2.ord ? 1 : 0; }
        });
        for (Stats.Col col : cols) {
            List<Stats.Card> cs = new ArrayList<>();
            for (Stats.Card c : live) if (hs.get(c.id).col == col.id) cs.add(c);
            Collections.sort(cs, new Comparator<Stats.Card>() {
                @Override public int compare(Stats.Card a, Stats.Card c2) { return a.rank < c2.rank ? -1 : a.rank > c2.rank ? 1 : 0; }
            });
            b.append("## ").append(col.name).append(" (").append(cs.size()).append(")\n\n");
            int i = 0;
            for (Stats.Card c : cs) {
                b.append(++i).append(". ").append(c.title).append("\n");
                head(b, in, c);
                int[] p = Family.progress(nodes, c.id);
                if (p[1] > 0) b.append("   - Steps finished: ").append(p[0]).append("/").append(p[1]).append("\n");
                log(b, in, c);
            }
            if (cs.isEmpty()) b.append("(no cards)\n");
            b.append("\n");
        }
        // families: progress now (finished leaves of all leaves) from the same numbers as the statistics table
        Stats.Result all = Stats.compute(in, Stats.ALL);
        boolean any = false;
        for (Stats.FamRow f : all.fams) {
            if (f.id == 0) continue;
            if (!any) { b.append("## Families\n\n"); any = true; }
            b.append("- ").append(f.name).append(": ").append(f.finished).append("/").append(f.total).append(" steps finished\n");
        }
        if (any) b.append("\n");
        return b.toString();
    }
}
