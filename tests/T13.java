package pl.littlekanban;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** Save and clear (Clear, PLAN.md 25): what may leave the board, and the file it is written to. Answers written by hand. */
final class T13 {
    private T13() {}
    static final long D = 86_400_000L, NOW = 1_798_800_000_000L; // 2027-01-01 10:40 UTC
    static long ev = 0;

    static void card(Stats.Input in, long id, Long parent, long col, String title, String note, int daysAgo) {
        in.cards.add(new Stats.Card(id, parent, null, NOW - 40 * D, false, col, (int) id, title, note, null));
        in.events.add(new Stats.Ev(++ev, id, NOW - 40 * D, "create", null, 1L, null, null, null));
        if (col != 1) in.events.add(new Stats.Ev(++ev, id, NOW - daysAgo * D, "move", 1L, col, null, null, null));
    }

    static Stats.Input board() {
        Stats.Input in = new Stats.Input(NOW, TimeZone.getTimeZone("UTC"));
        in.cols.add(new Stats.Col(1, "Later", "backlog", 0, 0, false));
        in.cols.add(new Stats.Col(4, "Hotovo", "done", 1, 0, false));
        return in;
    }

    static void run() {
        Stats.Input in = board();
        card(in, 1, null, 4, "Today", "", 0);
        card(in, 2, null, 4, "Seven days ago", "", 7);
        card(in, 3, null, 4, "Eight days ago", "one\n## two", 8);
        card(in, 4, null, 1, "Open", "", 0);
        T.eq("clear: all takes every finished card, the latest first", Arrays.asList(1L, 2L, 3L), Clear.pick(in, Long.MAX_VALUE));
        T.eq("clear: older than a week leaves the last seven days", Arrays.asList(3L), Clear.pick(in, Clear.weekAgo(NOW, in.tz)));
        in.sessions.add(new Stats.Sess(1, 3, "countdown", 1200, "stopped", 600, NOW - 9 * D, NOW - 9 * D + 600_000, "wrote it"));
        String md = Clear.markdown(in, Arrays.asList(1L, 3L), "x");
        T.eq("clear: the file has a section for each day, with note and log under the card", true, md.endsWith(
                "\n## 2027-01-01\n\n1. Today\n\n## 2026-12-24\n\n1. Eight days ago\n   - Note: one\n     ## two\n   - Log:\n     - 23 Dec 10:40 · 10 min · wrote it\n"));
        T.eq("clear: the file says how many cards it holds", true, md.startsWith("# Finished cards\n\n2 cards, saved 2027-01-01T"));
        T.eq("clear: the file's name begins with the day", "2027-01-01 Finished cards.md", Clear.fileName(NOW, in.tz));
        in.sessions.add(new Stats.Sess(2, 1, "countdown", 1200, "uncertain", 600, NOW - D, NOW, null));
        T.eq("clear: a card whose time still has to be corrected stays", Arrays.asList(2L, 3L), Clear.pick(in, Long.MAX_VALUE));

        in = board();
        card(in, 1, null, 1, "Open parent", "", 0);
        card(in, 2, 1L, 4, "Its finished step", "", 20);
        T.eq("clear: a finished step of an open card stays, so its 1/2 is still true", Collections.<Long>emptyList(), Clear.pick(in, Long.MAX_VALUE));

        in = board();
        card(in, 1, null, 4, "Parent", "", 2);
        card(in, 2, 1L, 4, "Step", "", 20);
        card(in, 3, 2L, 4, "Step of a step", "", 21);
        T.eq("clear: a finished card goes with all its steps", Arrays.asList(1L, 2L, 3L), Clear.pick(in, Long.MAX_VALUE));
        T.eq("clear: an old step waits for its recent parent", Collections.<Long>emptyList(), Clear.pick(in, Clear.weekAgo(NOW, in.tz)));
        T.eq("clear: a step names its card in the file", true, Clear.markdown(in, Clear.pick(in, Long.MAX_VALUE), "x").contains("1. Step\n   - Step of: Parent\n"));
        in.cards.set(2, new Stats.Card(3, 2L, null, 0, false, 1, 0, "Step of a step", "", null));
        T.eq("clear: one open step keeps the whole card", Collections.<Long>emptyList(), Clear.pick(in, Long.MAX_VALUE));

        in = board(); // the column's role was changed to done later: no event says when the card was finished
        in.cards.add(new Stats.Card(1, null, null, 0, false, 4, 0, "No date", "", null));
        T.eq("clear: a card with no known finish is never called old", Collections.<Long>emptyList(), Clear.pick(in, Clear.weekAgo(NOW, in.tz)));
        T.eq("clear: and goes with all, under its own heading", true, Clear.markdown(in, Clear.pick(in, Long.MAX_VALUE), "x").contains("\n## Day not known\n\n1. No date\n"));

        in = board();
        card(in, 1, null, 4, "Cleared this week", "", 1);
        in.cards.set(0, new Stats.Card(1, null, null, NOW - 40 * D, true, 4, 0, "Cleared this week", "", null));
        in.events.add(new Stats.Ev(++ev, 1, NOW, "archive", 4L, null, 0, null, null));
        T.eq("clear: a cleared card is not picked again", Collections.<Long>emptyList(), Clear.pick(in, Long.MAX_VALUE));
        T.eq("clear: and the statistics still count it", 1, Stats.compute(in, Stats.WEEK).finished);
    }
}
