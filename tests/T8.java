package pl.littlekanban;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Phase E checks (v0.3 beta2): the session log line (SessionLog), session counts (Calm), the new start lengths (Free), the memo in the exports and in old backups. Answers are written by hand. */
final class T8 {
    private T8() {}

    static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    static final long MIN = 60_000L, H = 3_600_000L, D = 24 * H;
    static final long DEC6 = T6.DAY - D; // 2026-12-06 00:00 UTC
    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }

    static void run() { log(); counts(); presets(); exports(); backups(); }

    static void log() {
        eq("a log line has the day, the time, the length and the memo", "6 Dec 14:05 · 20 min · drafted the intro", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 1200, "drafted the intro", UTC));
        eq("with no memo the line ends at the length", "6 Dec 14:05 · 20 min", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 1200, null, UTC));
        eq("an empty memo is the same as none", "6 Dec 14:05 · 20 min", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 1200, "  \n ", UTC));
        eq("a corrected session shows the corrected length", "6 Dec 14:05 · 12 min · drafted the intro", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 12 * 60, "drafted the intro", UTC));
        eq("a session that began before midnight shows its start day", "6 Dec 23:50 · 20 min", SessionLog.line(DEC6 + 23 * H + 50 * MIN, 1200, null, UTC));
        eq("a time before ten has a leading zero", "7 Dec 09:05 · 10 min", SessionLog.line(T6.DAY + 9 * H + 5 * MIN, 600, null, UTC));
        eq("under a minute says so", "6 Dec 14:05 · under 1 min", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 59, null, UTC));
        eq("over an hour shows hours and minutes", "6 Dec 14:05 · 1 h 5 min", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 3900, null, UTC));
        eq("the day is the one in the phone's zone", "7 Dec 00:50 · 20 min", SessionLog.line(DEC6 + 23 * H + 50 * MIN, 1200, null, TimeZone.getTimeZone("Europe/Warsaw")));
        eq("a memo on several lines becomes one line", "6 Dec 14:05 · 20 min · a b", SessionLog.line(DEC6 + 14 * H + 5 * MIN, 1200, " a\n b ", UTC));
        StringBuilder sb = new StringBuilder(); for (int i = 0; i < 250; i++) sb.append('x');
        eq("a long memo is cut to 200 characters", 200, SessionLog.clean(sb.toString()).length());
        eq("an uncertain session has no line", null, SessionLog.lineFor("uncertain", DEC6, 600, null, UTC));
        eq("a running session has no line yet", null, SessionLog.lineFor("active", DEC6, 600, null, UTC));
        eq("a paused session has no line yet", null, SessionLog.lineFor("paused", DEC6, 600, null, UTC));
        eq("a stopped session has a line", "6 Dec 00:00 · 10 min", SessionLog.lineFor("stopped", DEC6, 600, null, UTC));
        eq("a finished countdown has a line", "6 Dec 00:00 · 10 min", SessionLog.lineFor("done", DEC6, 600, null, UTC));
    }

    static void counts() {
        eq("a finished countdown counts", true, Calm.counts("done"));
        eq("a session stopped early counts", true, Calm.counts("stopped"));
        eq("a running session counts", true, Calm.counts("active"));
        eq("a paused session counts", true, Calm.counts("paused"));
        eq("an uncertain session does not count until it is kept", false, Calm.counts("uncertain"));
        eq("a kept session is stopped and so counts", true, Calm.counts("stopped"));
        List<Family.Node> nodes = new ArrayList<>();
        nodes.add(new Family.Node(1, null, false)); nodes.add(new Family.Node(2, 1L, false)); nodes.add(new Family.Node(3, 1L, false));
        nodes.add(new Family.Node(4, 3L, false)); nodes.add(new Family.Node(5, null, false));
        Map<Long, long[]> own = new HashMap<>();
        own.put(1L, new long[]{1, 600}); own.put(2L, new long[]{2, 1500}); own.put(4L, new long[]{1, 300}); own.put(5L, new long[]{7, 7});
        long[] p = Calm.sessionSums(nodes, own, 1);
        eq("a parent counts its own sessions and those of its steps at any depth", 4L, p[0]);
        eq("a parent adds up the time of its steps too", 2400L, p[1]);
        eq("a step counts only its own sessions", 2L, Calm.sessionSums(nodes, own, 2)[0]);
        eq("a middle step counts its own step", 1L, Calm.sessionSums(nodes, own, 3)[0]);
        eq("a card with no sessions counts none", 0L, Calm.sessionSums(nodes, new HashMap<Long, long[]>(), 1)[0]);
        eq("another family's sessions are not added", 4L, Calm.sessionSums(nodes, own, 1)[0]);
    }

    static void presets() {
        eq("with 60 free minutes the suggestion is 50", 50, Free.suggestMinutes(60));
        eq("with 55 free minutes the suggestion is 50", 50, Free.suggestMinutes(55));
        eq("with 54 free minutes the suggestion is 20", 20, Free.suggestMinutes(54));
        eq("with 25 free minutes the suggestion is 20", 20, Free.suggestMinutes(25));
        eq("with 24 free minutes the suggestion is 10", 10, Free.suggestMinutes(24));
        eq("with no free time the suggestion is 10", 10, Free.suggestMinutes(0));
        eq("with the whole day free the suggestion is 50", 50, Free.suggestMinutes(Integer.MAX_VALUE));
    }

    static Stats.Input input() {
        Stats.Input in = new Stats.Input(T6.DAY + 20 * H, UTC);
        in.cols.add(new Stats.Col(1, "Doing", "active", 0, 3, false));
        in.cards.add(new Stats.Card(1, null, null, DEC6, false, 1, 0, "Write", "", null));
        in.cards.add(new Stats.Card(2, null, null, DEC6, false, 1, 1, "Other", "", null));
        in.events.add(new Stats.Ev(1, 1, DEC6, "create", 1L, null));
        in.events.add(new Stats.Ev(2, 2, DEC6, "create", 1L, null));
        in.sessions.add(new Stats.Sess(1, 1, "countdown", 1200, "done", 1200, DEC6 + 14 * H, DEC6 + 14 * H + 20 * MIN, "drafted the intro"));
        in.sessions.add(new Stats.Sess(2, 1, "countdown", 1200, "stopped", 300, DEC6 + 15 * H, DEC6 + 15 * H + 5 * MIN, null));
        in.sessions.add(new Stats.Sess(3, 1, "stopwatch", 0, "uncertain", 900, DEC6 + 16 * H, DEC6 + 16 * H + 15 * MIN, "not shown"));
        in.sessions.add(new Stats.Sess(4, 2, "stopwatch", 0, "stopped", 600, DEC6 + 17 * H, DEC6 + 17 * H + 10 * MIN, "=SUM(A1)"));
        return in;
    }

    static void exports() {
        String[] l = Export.sessionsCsv(input()).split("\r\n");
        eq("the sessions header ends with the memo column", "session_id,card_id,card,mode,planned_s,started,ended,active_s,status,correction_s,memo", l[0]);
        eq("a memo is the last cell of its session", "1,1,Write,countdown,1200,2026-12-06T14:00:00Z,2026-12-06T14:20:00Z,1200,done,0,drafted the intro", l[1]);
        eq("a session with no memo has an empty last cell", "2,1,Write,countdown,1200,2026-12-06T15:00:00Z,2026-12-06T15:05:00Z,300,stopped,0,", l[2]);
        eq("a memo that starts with = gets a leading apostrophe", "4,2,Other,stopwatch,,2026-12-06T17:00:00Z,2026-12-06T17:10:00Z,600,stopped,0,'=SUM(A1)", l[4]);
        eq("a memo with a comma is quoted", true, Export.sessionsCsv(withMemo("a, b")).contains(",\"a, b\"\r\n"));
        Stats.Input in = input();
        List<String> log = Export.logLines(in, 1);
        eq("a card's log has its settled sessions only", 2, log.size());
        eq("the log is newest first", "6 Dec 15:00 · 5 min", log.get(0));
        eq("the log line has the memo", "6 Dec 14:00 · 20 min · drafted the intro", log.get(1));
        String md = Export.markdown(in, Stats.compute(in, Stats.WEEK), "B", "x");
        eq("the Markdown lists the log under the card", true, md.contains("1. Write\n   - Log:\n     - 6 Dec 15:00 · 5 min\n     - 6 Dec 14:00 · 20 min · drafted the intro\n"));
        eq("the Markdown leaves an uncertain session out of the log", false, md.contains("not shown"));
        eq("the Markdown never says done", false, md.toLowerCase().contains("done"));
    }

    static Stats.Input withMemo(String memo) {
        Stats.Input in = input();
        in.sessions.set(0, new Stats.Sess(1, 1, "countdown", 1200, "done", 1200, DEC6 + 14 * H, DEC6 + 14 * H + 20 * MIN, memo));
        return in;
    }

    static void backups() {
        Backup.Snap old = T5.sample(); // schema 3: its work_sessions have no memo column
        eq("a backup of schema 3 without memo is accepted by schema 4", null, Backup.check(old, 4));
        eq("a backup of schema 4 is accepted by schema 4", null, Backup.check(withMemoColumn(4), 4));
        eq("a backup of schema 5 is refused by schema 4", true, Backup.check(withMemoColumn(5), 4) != null);
        Backup.Snap n = withMemoColumn(4);
        String json = Backup.write(n);
        Backup.Snap back = T5.readOrNull(json);
        eq("a memo survives a backup written and read back", json, back == null ? null : Backup.write(back));
        eq("the memo column is in the written backup", true, json.contains("\"memo\"") && json.contains("drafted the intro"));
        eq("an older backup is written back without inventing a memo column", false, Backup.write(old).contains("\"memo\""));
    }

    static Backup.Snap withMemoColumn(int schema) {
        Backup.Snap s = T5.sample();
        s.schema = schema;
        T5.table(s, "work_sessions", T5.cols("id", "card_id", "mode", "planned_s", "started_wall", "run_since_wall", "active_s", "ended_wall", "status", "note", "run_wall", "run_elapsed", "boot_count", "last_seen_wall", "memo"),
                T5.row(1L, 1L, "countdown", 1500L, 4000L, null, 60L, 64000L, "stopped", null, null, null, null, 64000L, "drafted the intro"));
        return s;
    }
}
