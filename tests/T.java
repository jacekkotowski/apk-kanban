package pl.littlekanban;

import java.util.Arrays;
import java.util.List;

/** Tiny test runner, no libraries (as in Stash Reader). A failed check prints one line; any failure exits non-zero. */
public final class T {
    static int fails = 0, runs = 0;

    static void eq(String name, Object want, Object got) {
        runs++;
        boolean ok = want == null ? got == null : want.equals(got);
        if (!ok) { fails++; System.out.println("FAIL " + name + ": wanted <" + want + "> got <" + got + ">"); }
    }

    static List<Long> L(long... v) { Long[] o = new Long[v.length]; for (int i = 0; i < v.length; i++) o[i] = v[i]; return Arrays.asList(o); }

    public static void main(String[] a) {
        pinch();
        ranks();
        flow();
        System.out.println(runs + " checks, " + fails + " failed");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void pinch() {
        eq("a pinch never goes below the smallest density", 70, Pinch.zoomFor(100, 0.1f));
        eq("a pinch never goes above the largest density", 170, Pinch.zoomFor(100, 5f));
        eq("a pinch moves in steps of ten percent", 120, Pinch.zoomFor(100, 1.18f));
        eq("a broken scale keeps the size", 100, Pinch.zoomFor(100, Float.NaN));
    }

    static void ranks() {
        eq("swiping up moves a card one place higher", L(2, 1, 3), Ranks.shift(L(1, 2, 3), 2, -1));
        eq("swiping down moves a card one place lower", L(1, 3, 2), Ranks.shift(L(1, 2, 3), 2, 1));
        eq("the top card cannot move higher than first", L(1, 2, 3), Ranks.shift(L(1, 2, 3), 1, -1));
        eq("the last card cannot move lower than last", L(1, 2, 3), Ranks.shift(L(1, 2, 3), 3, 1));
        eq("a card not in the column leaves the order alone when shifted", L(1, 2), Ranks.shift(L(1, 2), 9, 1));
        eq("a new card can be placed at the top", L(9, 1, 2), Ranks.place(L(1, 2), 9, 0));
        eq("a place past the end puts the card last", L(1, 2, 9), Ranks.place(L(1, 2), 9, 99));
        eq("the first card of the active column is priority 1", 1, Ranks.level(0, true));
        eq("the third card of the active column is priority 3", 3, Ranks.level(2, true));
        eq("the fourth card of the active column has no priority style", 0, Ranks.level(3, true));
        eq("cards in other columns have no priority style", 0, Ranks.level(0, false));
    }

    static void flow() {
        eq("a card entering an active column gets its started time", 100L, Flow.started(null, "active", 100));
        eq("a card entering a blocked column gets its started time", 100L, Flow.started(null, "blocked", 100));
        eq("a card entering a backlog column has no started time", null, Flow.started(null, "backlog", 100));
        eq("a card entering a custom column has no started time", null, Flow.started(null, "custom", 100));
        eq("a card that already started keeps its first started time", 50L, Flow.started(50L, "active", 100));
        eq("entering a done column sets the done time", 100L, Flow.done(null, "active", "done", 100));
        eq("leaving a done column clears the done time", null, Flow.done(70L, "done", "active", 100));
        eq("moving between two done columns keeps the done time", 70L, Flow.done(70L, "done", "done", 100));
        eq("moving between other columns leaves the done time empty", null, Flow.done(null, "backlog", "active", 100));
        eq("a known role is valid", true, Flow.validRole("blocked"));
        eq("an unknown role is refused", false, Flow.validRole("Do Now"));
        eq("a column name is trimmed", "Review", Flow.clean("  Review ", 40));
        eq("an empty column name is refused", null, Flow.clean("   ", 40));
        eq("a long column name is cut", 5, Flow.clean("abcdefghij", 5).length());
        eq("a WIP limit of 3 is read", 3, Flow.wipLimit(" 3 "));
        eq("a WIP limit of zero means no limit", null, Flow.wipLimit("0"));
        eq("a WIP limit that is not a number means no limit", null, Flow.wipLimit("abc"));
        eq("a WIP limit left empty means no limit", null, Flow.wipLimit(""));
        List<List<Long>> m = Ranks.moveBetween(L(1, 2, 3), L(7, 8), 2, 0);
        eq("a card moved to another column leaves the source order without it", L(1, 3), m.get(0));
        eq("a card moved to another column goes to the top of the target", L(2, 7, 8), m.get(1));
        eq("a card moved to a chosen index lands there", L(7, 2, 8), Ranks.moveBetween(L(1, 2), L(7, 8), 2, 1).get(1));
        eq("a card moved into an empty column is its only card", L(2), Ranks.moveBetween(L(1, 2), L(), 2, 0).get(1));
        eq("columns can be reordered with the same shift", L(2, 1, 3), Ranks.shift(L(1, 2, 3), 1, 1));
    }
}
