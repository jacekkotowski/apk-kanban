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
        timer();
        calm();
        family();
        T5.run();
        System.out.println(runs + " checks, " + fails + " failed");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void pinch() {
        eq("a pinch never goes below the smallest density", 70, Pinch.zoomFor(100, 0.1f));
        eq("a pinch never goes above the largest density", 170, Pinch.zoomFor(100, 5f));
        eq("a pinch moves in steps of ten percent", 120, Pinch.zoomFor(100, 1.18f));
        eq("a broken scale keeps the size", 100, Pinch.zoomFor(100, Float.NaN));
        eq("a normal font size leaves the density as it is", 120, Pinch.effective(120, 1f));
        eq("a large font size of 1.3 makes the text 130 percent of the density", 130, Pinch.effective(100, 1.3f));
        eq("the density and the font size multiply", 156, Pinch.effective(120, 1.3f));
        eq("the text zoom never goes above 250 percent", 250, Pinch.effective(170, 2f));
        eq("the text zoom never goes below 70 percent", 70, Pinch.effective(70, 0.5f));
        eq("a broken font size counts as normal", 100, Pinch.effective(100, Float.NaN));
        eq("a zero font size counts as normal", 100, Pinch.effective(100, 0f));
        eq("a density outside its range is first brought into it", 170, Pinch.effective(500, 1f));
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

    // ---- Timer: clocks are plain numbers here, so every case fakes them. Minutes are written as m * MIN ms. ----
    static final long MIN = 60_000L, HOUR = 3_600_000L, T0 = 1_700_000_000_000L;

    /** A running session that started at wall T0, elapsed 1,000,000 and boot 5. */
    static Timer.S running(boolean countdown, long plannedS, long activeS, long lastSeen) {
        return new Timer.S(countdown, plannedS, activeS, "active", T0, 1_000_000L, 5, lastSeen);
    }

    static void timer() {
        Timer.S c25 = running(true, 1500, 0, T0);
        // measuring a stretch
        eq("the same boot measures by the monotonic clock", 10 * MIN, Timer.stretchMs(T0, 1_000_000L, 5, T0 + 10 * MIN, 1_000_000L + 10 * MIN, 5));
        eq("a wall clock jumped forward does not change a same-boot stretch", 10 * MIN, Timer.stretchMs(T0, 1_000_000L, 5, T0 + 5 * HOUR, 1_000_000L + 10 * MIN, 5));
        eq("a wall clock set back does not change a same-boot stretch", 10 * MIN, Timer.stretchMs(T0, 1_000_000L, 5, T0 - 2 * HOUR, 1_000_000L + 10 * MIN, 5));
        eq("after a reboot the stretch falls back to the wall clock", 30 * MIN, Timer.stretchMs(T0, 1_000_000L, 5, T0 + 30 * MIN, 2000L, 6));
        eq("a wall clock earlier than the start after a reboot gives an unknown length", -1L, Timer.stretchMs(T0, 1_000_000L, 5, T0 - 1000, 2000L, 6));
        // phones that report a boot count of 0: the boot moment seen by the wall clock decides
        eq("with no boot count, a reboot after which the phone ran longer still falls back to the wall clock", 3 * HOUR,
                Timer.stretchMs(T0, 10 * MIN, 0, T0 + 3 * HOUR, 2 * HOUR, 0));
        eq("with no boot count, the same boot still uses the monotonic clock", 10 * MIN,
                Timer.stretchMs(T0, 1_000_000L, 0, T0 + 10 * MIN, 1_000_000L + 10 * MIN, 0));
        eq("with no boot count, a small wall-clock correction is still the same boot", 10 * MIN,
                Timer.stretchMs(T0, 1_000_000L, 0, T0 + 10 * MIN + 30_000, 1_000_000L + 10 * MIN, 0));
        Timer.Outcome u = Timer.settle(running(false, 0, 120, T0), T0 - 1000, 2000L, 6, Timer.PAUSE, 0);
        eq("an unknown stretch makes the session uncertain", "uncertain", u.status);
        eq("an unknown stretch adds no time", 120L, u.activeS);
        eq("an unknown stretch writes no interval", 0L, u.ivSecs);
        // countdown cap
        Timer.Outcome d = Timer.settle(c25, T0 + 40 * MIN, 1_000_000L + 40 * MIN, 5, Timer.RECOVER, 0);
        eq("a countdown past its target becomes done", "done", d.status);
        eq("a countdown past its target logs exactly the target", 1500L, d.activeS);
        eq("a countdown ends at the moment the target was reached", T0 + 25 * MIN, d.endWall);
        eq("the last interval of a countdown has the target length", 1500L, d.ivSecs);
        Timer.Outcome e = Timer.settle(c25, T0 + 10 * MIN, 1_000_000L + 10 * MIN, 5, Timer.RECOVER, 0);
        eq("a countdown before its target stays active", "active", e.status);
        eq("a running countdown is not closed by recovery", 0L, e.ivSecs);
        // pause and resume
        Timer.Outcome p1 = Timer.settle(c25, T0 + 10 * MIN, 1_000_000L + 10 * MIN, 5, Timer.PAUSE, 0);
        eq("pausing closes the stretch as an interval", 600L, p1.ivSecs);
        eq("pausing adds the stretch to the active time", 600L, p1.activeS);
        eq("pausing makes the session paused", "paused", p1.status);
        Timer.S paused = Timer.apply(c25, p1);
        Timer.Outcome r = Timer.resume(paused, T0 + 20 * MIN, 5_000_000L, 5);
        eq("resuming makes the session active again", "active", r.status);
        Timer.S again = Timer.apply(paused, r);
        Timer.Outcome p2 = Timer.settle(again, T0 + 25 * MIN, 5_000_000L + 5 * MIN, 5, Timer.PAUSE, 0);
        eq("pause and resume sum the running stretches", 900L, p2.activeS);
        eq("the time between pause and resume is not counted", T0 + 20 * MIN, p2.ivStart);
        Timer.Outcome fin = Timer.settle(again, T0 + 60 * MIN, 5_000_000L + 60 * MIN, 5, Timer.RECOVER, 0);
        eq("a resumed countdown still stops at the total target", 1500L, fin.activeS);
        eq("a resumed countdown ends when its remaining time ran out", T0 + 20 * MIN + 900_000L, fin.endWall);
        eq("the alarm of a resumed countdown rings after the remaining time", 5_000_000L + 900_000L, Timer.alarmElapsed(again, 5));
        eq("no alarm is set after a reboot", -1L, Timer.alarmElapsed(again, 6));
        eq("no alarm is set for a stopwatch", -1L, Timer.alarmElapsed(running(false, 0, 0, T0), 5));
        // stop
        Timer.Outcome st = Timer.settle(c25, T0 + 7 * MIN, 1_000_000L + 7 * MIN, 5, Timer.STOP, 0);
        eq("stopping early keeps the partial time", 420L, st.activeS);
        eq("stopping early marks the session stopped", "stopped", st.status);
        eq("stopping early ends the session where the work ended", T0 + 7 * MIN, st.endWall);
        Timer.Outcome st2 = Timer.settle(Timer.apply(c25, st), T0 + 9 * MIN, 1_000_000L + 9 * MIN, 5, Timer.STOP, 0);
        eq("a duplicate stop changes nothing", false, st2.changed);
        eq("a stop after the countdown finished changes nothing", false, Timer.settle(Timer.apply(c25, d), T0 + 50 * MIN, 1_000_000L + 50 * MIN, 5, Timer.STOP, 0).changed);
        Timer.Outcome sp = Timer.settle(paused, T0 + 99 * MIN, 9L, 5, Timer.STOP, T0 + 10 * MIN);
        eq("stopping a paused session ends it at its last pause", T0 + 10 * MIN, sp.endWall);
        eq("stopping a paused session adds no time", 600L, sp.activeS);
        // stopwatch
        Timer.S sw = running(false, 0, 0, T0);
        Timer.Outcome w1 = Timer.settle(sw, T0 + 4 * HOUR, 1_000_000L + 4 * HOUR, 5, Timer.RECOVER, 0);
        eq("a stopwatch unseen for over three hours becomes uncertain", "uncertain", w1.status);
        eq("an uncertain stopwatch keeps what the clocks measured", 4 * 3600L, w1.activeS);
        Timer.Outcome w2 = Timer.settle(running(false, 0, 0, T0 + 3 * HOUR + 50 * MIN), T0 + 4 * HOUR, 1_000_000L + 4 * HOUR, 5, Timer.RECOVER, 0);
        eq("a stopwatch seen recently is not uncertain", "active", w2.status);
        Timer.Outcome w3 = Timer.settle(sw, T0 + 4 * HOUR, 1_000_000L + 4 * HOUR, 5, Timer.STOP, 0);
        eq("stopping a stopwatch nobody watched for hours still asks the user", "uncertain", w3.status);
        Timer.Outcome w4 = Timer.settle(sw, T0 + 2 * HOUR, 1_000_000L + 2 * HOUR, 5, Timer.STOP, 0);
        eq("a stopwatch has no cap", 7200L, w4.activeS);
        // recover
        Timer.S s1 = Timer.apply(c25, d);
        eq("recover is idempotent after a finish", false, Timer.settle(s1, T0 + 80 * MIN, 1_000_000L + 80 * MIN, 5, Timer.RECOVER, 0).changed);
        Timer.S s2 = Timer.apply(running(false, 0, 0, T0), w1);
        eq("recover is idempotent after an uncertain mark", false, Timer.settle(s2, T0 + 9 * HOUR, 9L, 6, Timer.RECOVER, 0).changed);
        Timer.Outcome t1 = Timer.settle(sw, T0 + 2 * MIN, 1_000_000L + 2 * MIN, 5, Timer.RECOVER, 0);
        eq("recovery on a running session refreshes last seen", T0 + 2 * MIN, t1.lastSeen);
        eq("recovery twice at the same moment writes only once", false, Timer.settle(Timer.apply(sw, t1), T0 + 2 * MIN, 1_000_000L + 2 * MIN, 5, Timer.RECOVER, 0).changed);
        // display
        eq("the live time of a running countdown is capped at its target", 1500L, Timer.liveSecs(c25, T0 + 99 * MIN, 1_000_000L + 99 * MIN, 5));
        eq("the live time of a running stopwatch counts the stretch", 600L, Timer.liveSecs(sw, T0 + 10 * MIN, 1_000_000L + 10 * MIN, 5));
        eq("the live time of a paused session is its active time", 600L, Timer.liveSecs(paused, T0 + 99 * MIN, 9L, 5));
        // midnight
        long midnight = T0 - T0 % 86_400_000L + 86_400_000L;
        Timer.Outcome night = Timer.settle(new Timer.S(false, 0, 0, "active", midnight - 10 * MIN, 1_000_000L, 5, midnight - 10 * MIN), midnight + 20 * MIN, 1_000_000L + 30 * MIN, 5, Timer.STOP, 0);
        long ns = night.ivStart, ne = night.ivStart + night.ivSecs * 1000;
        eq("a stretch across midnight keeps its full length", 1800L, night.ivSecs);
        eq("the part of a stretch before midnight is clipped to the first day", 10 * MIN, Timer.clipMs(ns, ne, midnight - 86_400_000L, midnight));
        eq("the part of a stretch after midnight is clipped to the second day", 20 * MIN, Timer.clipMs(ns, ne, midnight, midnight + 86_400_000L));
        eq("an interval outside the period adds nothing", 0L, Timer.clipMs(ns, ne, midnight + 86_400_000L, midnight + 2 * 86_400_000L));
    }

    static void calm() {
        eq("the old default Backlog becomes Later", "Later", Calm.renamed("Backlog"));
        eq("the old default Do Now becomes Doing", "Doing", Calm.renamed("Do Now"));
        eq("the old default Blocked becomes Waiting", "Waiting", Calm.renamed("Blocked"));
        eq("the old default Done becomes Finished", "Finished", Calm.renamed("Done"));
        eq("a name the user changed is never renamed", null, Calm.renamed("Done by Friday"));
        eq("a name that differs by one letter is never renamed", null, Calm.renamed("done"));
        eq("a name with a space added is never renamed", null, Calm.renamed("Done "));
        eq("a new default name is not renamed again", null, Calm.renamed("Finished"));
        eq("an empty name is not renamed", null, Calm.renamed(null));
        long now = 100L * 86_400_000L;
        eq("a Later card untouched for 30 days is someday", true, Calm.someday("backlog", now - 30L * 86_400_000L, now));
        eq("a Later card untouched for 29 days is not someday", false, Calm.someday("backlog", now - 29L * 86_400_000L, now));
        eq("a card in Doing is never someday", false, Calm.someday("active", now - 90L * 86_400_000L, now));
        eq("a card with no known event is never someday", false, Calm.someday("backlog", 0, now));
        java.util.TimeZone w = java.util.TimeZone.getTimeZone("Europe/Warsaw");
        long noon = 1_790_000_000_000L; // a fixed moment
        long ds = Calm.dayStart(noon, w), de = Calm.dayEnd(noon, w);
        eq("today starts at or before now", true, ds <= noon);
        eq("today ends after now", true, de > noon);
        eq("an ordinary day is 24 hours long", 86_400_000L, de - ds);
        eq("the start of today is local midnight", 0, new java.util.GregorianCalendar(w) {{ setTimeInMillis(ds); }}.get(java.util.Calendar.HOUR_OF_DAY));
        long fall = 1792929600000L; // 25 October 2026, the day Warsaw sets its clocks back
        eq("the day the clocks go back is 25 hours long", 25L * 3_600_000L, Calm.dayEnd(fall, w) - Calm.dayStart(fall, w));
    }

    static java.util.List<Family.Node> tree(Object... spec) { // triples: id, parent (null = none), done
        java.util.List<Family.Node> out = new java.util.ArrayList<>();
        for (int i = 0; i < spec.length; i += 3)
            out.add(new Family.Node(((Number) spec[i]).longValue(), spec[i + 1] == null ? null : Long.valueOf(((Number) spec[i + 1]).longValue()), (Boolean) spec[i + 2]));
        return out;
    }

    static void family() {
        eq("the palette has eight light colours", 8, Family.LIGHT.length);
        eq("the palette has eight dark colours", 8, Family.DARK.length);
        eq("the palette has eight names", 8, Family.NAMES.length);
        eq("no two light colours are the same", 8, new java.util.HashSet<>(Arrays.asList(Family.LIGHT)).size());
        eq("no two dark colours are the same", 8, new java.util.HashSet<>(Arrays.asList(Family.DARK)).size());
        eq("the first family gets the first colour", 0, Family.nextColour(new int[]{}));
        eq("the second family gets the second colour", 1, Family.nextColour(new int[]{0}));
        eq("colours are handed out in creation order", 3, Family.nextColour(new int[]{0, 1, 2}));
        eq("the eighth family gets the eighth colour", 7, Family.nextColour(new int[]{0, 1, 2, 3, 4, 5, 6}));
        eq("the ninth family starts the palette again", 0, Family.nextColour(new int[]{0, 1, 2, 3, 4, 5, 6, 7}));
        eq("a colour that is free is used before one that is taken twice", 2, Family.nextColour(new int[]{0, 1, 0, 1, 3, 4, 5, 6, 7}));
        eq("a damaged colour number is ignored", 0, Family.nextColour(new int[]{99, -1}));
        eq("a family is shown by the capital of its name", "P", Family.initial("plan the trip"));
        eq("a family name that starts with a quote still has an initial", "T", Family.initial("\"tidy\" the desk"));
        eq("a family name with only symbols has a question mark", "?", Family.initial("..."));
        eq("an empty family name has a question mark", "?", Family.initial(null));
        eq("a Polish capital is kept", "Ł", Family.initial("łazienka"));

        java.util.List<Family.Node> t = tree(1, null, false, 2, 1L, true, 3, 1L, false, 4, 1L, false);
        eq("a parent shows the finished steps and all steps", Arrays.asList(1, 3), Arrays.asList(Family.progress(t, 1)[0], Family.progress(t, 1)[1]));
        eq("a card with no steps has no progress", 0, Family.progress(t, 2)[1]);
        eq("a card with no steps is a leaf", true, Family.isLeaf(t, 2));
        eq("a card with steps is not a leaf", false, Family.isLeaf(t, 1));
        eq("a parent is not one of its own leaves", L(2, 3, 4), Family.leaves(t, 1));
        java.util.List<Family.Node> deep = tree(1, null, false, 2, 1L, false, 3, 1L, true, 4, 2L, true, 5, 2L, false);
        eq("progress counts the leaves below a split step, not the step", Arrays.asList(2, 3), Arrays.asList(Family.progress(deep, 1)[0], Family.progress(deep, 1)[1]));
        eq("a split step shows its own progress", Arrays.asList(1, 2), Arrays.asList(Family.progress(deep, 2)[0], Family.progress(deep, 2)[1]));
        eq("a finished split step is still not counted as an action", L(4, 5, 3), Family.leaves(deep, 1));
        eq("descendants include every depth", L(2, 3, 4, 5), Family.descendants(deep, 1));
        eq("the root of a deep step is the top card", 1L, Family.root(deep, 5));
        eq("the root of a top card is itself", 1L, Family.root(deep, 1));

        eq("a card can never be its own parent", true, Family.wouldCycle(deep, 2, 2));
        eq("a card can never become the child of its own step", true, Family.wouldCycle(deep, 1, 4));
        eq("a card can never become the child of its own child", true, Family.wouldCycle(deep, 1, 2));
        eq("a card may move under an unrelated card", false, Family.wouldCycle(tree(1, null, false, 2, null, false), 1, 2));
        eq("a step may move under its uncle", false, Family.wouldCycle(deep, 4, 3));
        eq("a damaged loop in the data is reported, not followed forever", true, Family.wouldCycle(tree(1, 2L, false, 2, 1L, false, 3, null, false), 3, 1));
        eq("a damaged loop does not hang the progress", 0, Family.progress(tree(1, 2L, false, 2, 1L, false), 1)[1]);

        eq("the last step finishing offers its parent", 1L, Family.parentToFinish(tree(1, null, false, 2, 1L, true, 3, 1L, true), 3));
        eq("a step that is not the last one offers nothing", -1L, Family.parentToFinish(tree(1, null, false, 2, 1L, true, 3, 1L, false), 2));
        eq("a parent that is already finished is not offered again", -1L, Family.parentToFinish(tree(1, null, true, 2, 1L, true, 3, 1L, true), 3));
        eq("a card that is not finished offers nothing", -1L, Family.parentToFinish(tree(1, null, false, 2, 1L, false), 2));
        eq("a card with no parent offers nothing", -1L, Family.parentToFinish(tree(1, null, true), 1));
        eq("the last leaf of a split step offers the split step first", 2L, Family.parentToFinish(tree(1, null, false, 2, 1L, false, 3, 1L, false, 4, 2L, true, 5, 2L, true), 5));
        eq("when the split step is finished the last leaf offers the top card", 1L, Family.parentToFinish(tree(1, null, false, 2, 1L, true, 3, 1L, true, 4, 2L, true), 3));
        eq("a split step with an open leaf blocks the top card", -1L, Family.parentToFinish(tree(1, null, false, 2, 1L, false, 3, 1L, true, 4, 2L, false), 3));
    }
}
