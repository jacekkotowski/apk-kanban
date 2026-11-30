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
}
