package pl.littlekanban;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Phase 5 checks: statistics, adviser, backup, exports, the next step of a parent.
 * One hand-made history (fx) with answers written by hand in this file, never taken from the code under test.
 *
 * The history (UTC, "now" is Saturday 2026-11-14 12:00, so the week is Mon 9 Nov to Mon 16 Nov and the month is November):
 *  card  1 "Reopened"         Later 3 Nov 09:00; Doing 3 Nov 10:00; Finished 4 Nov; Doing 5 Nov; Finished 10 Nov 10:00 (cycle 7 d)
 *  card  2 "Reopened and left open"  Doing 4 Nov 09:00; Finished 5 Nov; Doing again 6 Nov 09:00 and still there
 *  card  3 "Report"           a parent (family 1), in Doing since 2 Nov 08:00, with steps 4, 5, 6 and the archived step 10
 *  card  4 "Draft"            step; Doing 9 Nov 09:00; Finished 11 Nov 15:00 (cycle 2 d 6 h)
 *  card  5 "Review"           step; Doing 10 Nov 09:00; Waiting 11 Nov 09:00 to 13 Nov 09:00; Finished 13 Nov 18:00 (cycle 3 d 9 h)
 *  card  6 "Send"             step; still in Later, never started
 *  card  7 "Crosses the week" Doing 7 Nov 10:00; Waiting 8 Nov 18:00 to 9 Nov 06:00; Doing now
 *  card  8 "Never started"    Later 12 Nov 09:00; Finished 12 Nov 11:00 without ever being started
 *  card  9 "Archived finished" Doing 9 Nov 10:00; Finished 9 Nov 16:00 (cycle 6 h); archived 13 Nov
 *  card 10 "Old idea"         step (family 1) archived on 4 Nov, never finished
 *  card 11 "Waits for Bob"    Waiting since 13 Nov 10:00
 *  card 12 "Earlier this month" Doing 3 Nov 12:00; Finished 4 Nov 12:00 (cycle 1 d)
 *  card 13 "Today"            created in Doing 14 Nov 08:00; Finished 14 Nov 09:30 (cycle 1 h 30 min)
 */
final class T5 {
    private T5() {}

    static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    static final long H = 3_600_000L, D = 86_400_000L;
    static int evId;

    static long at(int day, int h, int m) { return LocalDateTime.of(2026, 11, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli(); }

    static void ev(Stats.Input in, long card, long when, String type, Long to, String info) { in.events.add(new Stats.Ev(++evId, card, when, type, to, info)); }
    static void cr(Stats.Input in, long card, long when, long to) { ev(in, card, when, "create", to, null); }
    static void mv(Stats.Input in, long card, long when, long to) { ev(in, card, when, "move", to, null); }
    static void mv(Stats.Input in, long card, long when, long to, String info) { ev(in, card, when, "move", to, info); }
    static void ar(Stats.Input in, long card, long when) { ev(in, card, when, "archive", null, null); }
    static void card(Stats.Input in, long id, Long parent, Long fam, long created, boolean archived, long col, int rank, String title) {
        in.cards.add(new Stats.Card(id, parent, fam, created, archived, col, rank, title, "", null));
    }
    static void card(Stats.Input in, long id, Long parent, Long fam, long created, boolean archived, long col, int rank) {
        card(in, id, parent, fam, created, archived, col, rank, "Card " + id);
    }
    static void sess(Stats.Input in, long id, long card, String mode, long planned, String status, long active, long start, long end) {
        in.sessions.add(new Stats.Sess(id, card, mode, planned, status, active, start, end));
        in.intervals.add(new Stats.Iv(id, id, start, end));
    }
    static void setStatus(Stats.Input in, long id, String status) {
        for (int i = 0; i < in.sessions.size(); i++) {
            Stats.Sess s = in.sessions.get(i);
            if (s.id == id) in.sessions.set(i, new Stats.Sess(s.id, s.card, s.mode, s.plannedS, status, s.activeS, s.startedWall, s.endedWall));
        }
    }

    static Stats.Input fx() {
        evId = 0;
        Stats.Input in = new Stats.Input(at(14, 12, 0), UTC);
        in.cols.add(new Stats.Col(1, "Later", "backlog", 0, 0, false));
        in.cols.add(new Stats.Col(2, "Doing", "active", 1, 3, false));
        in.cols.add(new Stats.Col(3, "Waiting", "blocked", 2, 0, false));
        in.cols.add(new Stats.Col(4, "Finished", "done", 3, 0, false));
        in.fams.add(new Stats.Fam(1, "Report"));
        card(in, 1, null, null, at(3, 9, 0), false, 4, 0, "Reopened");
        card(in, 2, null, null, at(3, 9, 30), false, 2, 1, "Reopened and left open");
        card(in, 3, null, 1L, at(2, 8, 0), false, 2, 0, "Report");
        card(in, 4, 3L, 1L, at(2, 8, 5), false, 4, 0, "Draft");
        card(in, 5, 3L, 1L, at(2, 8, 5), false, 4, 1, "Review");
        card(in, 6, 3L, 1L, at(2, 8, 5), false, 1, 0, "Send");
        card(in, 7, null, null, at(6, 10, 0), false, 2, 2, "Crosses the week");
        card(in, 8, null, null, at(12, 9, 0), false, 4, 2, "Never started");
        card(in, 9, null, null, at(3, 10, 0), true, 4, 3, "Archived finished");
        card(in, 10, 3L, 1L, at(2, 8, 6), true, 1, 1, "Old idea");
        card(in, 11, null, null, at(12, 10, 0), false, 3, 0, "Waits for Bob");
        card(in, 12, null, null, at(3, 10, 0), false, 4, 3, "Earlier this month");
        card(in, 13, null, null, at(14, 8, 0), false, 4, 4, "Today");
        cr(in, 1, at(3, 9, 0), 1); mv(in, 1, at(3, 10, 0), 2); mv(in, 1, at(4, 10, 0), 4); mv(in, 1, at(5, 10, 0), 2); mv(in, 1, at(10, 10, 0), 4);
        cr(in, 2, at(3, 9, 30), 1); mv(in, 2, at(4, 9, 0), 2); mv(in, 2, at(5, 9, 0), 4); mv(in, 2, at(6, 9, 0), 2);
        cr(in, 3, at(2, 8, 0), 2);
        cr(in, 4, at(2, 8, 5), 1); mv(in, 4, at(9, 9, 0), 2); mv(in, 4, at(11, 15, 0), 4);
        cr(in, 5, at(2, 8, 5), 1); mv(in, 5, at(10, 9, 0), 2); mv(in, 5, at(11, 9, 0), 3, "Waiting for Anna"); mv(in, 5, at(13, 9, 0), 2); mv(in, 5, at(13, 18, 0), 4);
        cr(in, 6, at(2, 8, 5), 1);
        cr(in, 7, at(6, 10, 0), 1); mv(in, 7, at(7, 10, 0), 2); mv(in, 7, at(8, 18, 0), 3); mv(in, 7, at(9, 6, 0), 2);
        cr(in, 8, at(12, 9, 0), 1); mv(in, 8, at(12, 11, 0), 4);
        cr(in, 9, at(3, 10, 0), 1); mv(in, 9, at(9, 10, 0), 2); mv(in, 9, at(9, 16, 0), 4); ar(in, 9, at(13, 10, 0));
        cr(in, 10, at(2, 8, 6), 1); ar(in, 10, at(4, 10, 0));
        cr(in, 11, at(12, 10, 0), 1); mv(in, 11, at(13, 10, 0), 3, "Waiting for Bob");
        cr(in, 12, at(3, 10, 0), 1); mv(in, 12, at(3, 12, 0), 2); mv(in, 12, at(4, 12, 0), 4);
        cr(in, 13, at(14, 8, 0), 2); mv(in, 13, at(14, 9, 30), 4);
        sess(in, 1, 3, "countdown", 1500, "done", 1500, at(9, 10, 0), at(9, 10, 25));       // the parent's own focus
        sess(in, 2, 4, "countdown", 1500, "stopped", 720, at(10, 14, 0), at(10, 14, 12));   // stopped early
        sess(in, 3, 5, "stopwatch", 0, "stopped", 3600, at(10, 23, 30), at(11, 0, 30));    // across midnight
        sess(in, 4, 7, "stopwatch", 0, "uncertain", 18000, at(12, 9, 0), at(12, 14, 0));   // nobody looked
        sess(in, 5, 2, "countdown", 3000, "done", 3000, at(13, 15, 0), at(13, 15, 50));
        sess(in, 6, 2, "stopwatch", 0, "stopped", 1800, at(14, 9, 0), at(14, 9, 30));
        sess(in, 7, 13, "countdown", 1500, "done", 1500, at(14, 8, 0), at(14, 8, 25));
        sess(in, 8, 12, "countdown", 1500, "done", 1500, at(3, 12, 0), at(3, 12, 25));      // this month, not this week
        sess(in, 9, 9, "stopwatch", 0, "stopped", 3600, at(9, 10, 0), at(9, 11, 0));
        sess(in, 10, 7, "stopwatch", 0, "stopped", 1800, at(8, 23, 45), at(9, 0, 15));      // across the start of the week
        return in;
    }

    static void run() {
        stats();
        statsPeriods();
        statsFocus();
        statsDst();
        adviser();
        backup();
        export();
        nextStep();
    }

    static void stats() {
        Stats.Input in = fx();
        Stats.Result w = Stats.compute(in, Stats.WEEK), t = Stats.compute(in, Stats.TODAY), m = Stats.compute(in, Stats.MONTH), a = Stats.compute(in, Stats.ALL);
        Map<Long, Stats.Hist> hs = Stats.replay(in);
        eq("a reopened card is finished at its last finish, not its first", at(10, 10, 0), hs.get(1L).finishedAt);
        eq("a reopened card counts once: seven finished in the month, not eight", 7, m.finished);
        eq("a reopened card counts in the week of its last finish: six finished in the week", 6, w.finished);
        eq("a card reopened and left open does not count as finished", null, hs.get(2L).finishedAt);
        eq("a card reopened and left open is still in progress", 3, w.wip);
        eq("a parent is not counted as doing now", 3, a.wip);
        eq("a step of a parent is an action: its finish is known", at(11, 15, 0), hs.get(4L).finishedAt);
        eq("another step of the parent is an action too", at(13, 18, 0), hs.get(5L).finishedAt);
        Stats.Input fp = fx();
        fp.cards.set(2, new Stats.Card(3, null, 1L, at(2, 8, 0), false, 4, 0, "Report", "", null));
        mv(fp, 3, at(14, 10, 0), 4);
        eq("a parent that is moved to Finished is still not an action", 1, Stats.compute(fp, Stats.TODAY).finished);
        eq("a finished parent does not change the month's finished number", 7, Stats.compute(fp, Stats.MONTH).finished);
        eq("a card with steps is not a leaf", false, hs.get(3L).leaf);
        eq("a step is a leaf", true, hs.get(4L).leaf);
        eq("an archived finished card still counts as finished", at(9, 16, 0), hs.get(9L).finishedAt);
        eq("an archived finished card is in the week's finished number", 6, w.finished);
        eq("a card finished without being started has no start", null, hs.get(8L).startedAt);
        eq("the cycle times of the week leave out a card that never started (n = 5, not 6)", 5, w.cycleN);
        eq("the median cycle time of the week", 194_400_000L, w.cycleMedianMs);
        eq("the 85th percentile of the week is the largest of five", 604_800_000L, w.cycleP85Ms);
        eq("the median cycle time of the month (six values, mean of the two middle)", 140_400_000L, m.cycleMedianMs);
        eq("the 85th percentile of the month is the sixth of six", 604_800_000L, m.cycleP85Ms);
        eq("one finished card in a day is only n = 1, no median", -1L, t.cycleMedianMs);
        eq("one finished card in a day has n = 1", 1, t.cycleN);
        eq("finished today", 1, t.finished);
        eq("finished this month", 7, m.finished);
        eq("finished ever", 7, a.finished);
        eq("waiting now", 1, w.waitingNow);
        eq("lead time n of the week", 6, w.leadN);
        eq("the median lead time of the week", 574_200_000L, w.leadMedianMs);
        eq("the oldest card in progress", 874_800_000L, w.ageOldestMs);
        eq("the median age of the three cards in progress", 612_000_000L, w.ageMedianMs);
        eq("three cards have an age", 3, w.ageN);
        eq("flow efficiency of the week: measured focus of the finished cards over their cycle times", true, Math.abs(w.flow - 0.008427268) < 1e-6);
        eq("flow efficiency counts five cards", 5, w.flowN);
        eq("sessions that reached their target in the week", 3, w.sessFull);
        eq("sessions stopped early in the week", 1, w.sessShorter);
        eq("stopwatch sessions in the week (the uncertain one is left out)", 4, w.sessStopwatch);
        eq("sessions in the month include an earlier full one", 4, m.sessFull);
        eq("sessions of today: one stopwatch", 1, t.sessStopwatch);
        eq("sessions of today: one full", 1, t.sessFull);

        // families
        Stats.FamRow f1 = w.fams.get(0), none = w.fams.get(w.fams.size() - 1);
        eq("the first family row is the family with the most focus", "Report", f1.name);
        eq("a family's progress counts only leaves: two finished", 2, f1.finished);
        eq("a family's total leaves leave out an archived unfinished step", 3, f1.total);
        eq("the family's focus includes its parent's own focus", 5820L, f1.focusS);
        eq("the family's waiting time of the week", 172_800_000L, f1.waitMs);
        eq("a family with two finished cards shows no median, only n = 2", -1L, f1.cycleMedianMs);
        eq("a family with two finished cards has n = 2", 2, f1.cycleN);
        eq("the last row is the cards without a family", "No family", none.name);
        eq("loose cards: five of eight leaves finished", 5, none.finished);
        eq("loose cards: eight leaves in all", 8, none.total);
        eq("loose cards' focus in the week", 10_800L, none.focusS);
        eq("loose cards' waiting time in the week (a stretch clipped at the week's start, plus a running one)", 115_200_000L, none.waitMs);
        eq("loose cards' median cycle time of the week (three values)", 21_600_000L, none.cycleMedianMs);
        eq("two rows in all", 2, w.fams.size());
        eq("the month's waiting time of loose cards", 136_800_000L, m.fams.get(m.fams.size() - 1).waitMs);
        eq("a waiting stretch is clipped to the period: today only the part of today", 43_200_000L, t.fams.get(t.fams.size() - 1).waitMs);
        eq("a waiting stretch is clipped to the period: the week counts only the part after Monday", 21_600_000L, waitOf(in, 7, Stats.bounds(in, Stats.WEEK)));
        eq("the same stretch counted whole over all time", 43_200_000L, waitOf(in, 7, new long[]{0, Long.MAX_VALUE / 4}));

        eq("median of an odd list", 3L, Stats.median(Arrays.asList(5L, 1L, 3L)));
        eq("median of an even list is the mean of the middle two", 25L, Stats.median(Arrays.asList(40L, 10L, 30L, 20L)));
        eq("median of nothing", -1L, Stats.median(new ArrayList<Long>()));
        eq("85th percentile (nearest rank) of four values is the fourth", 40L, Stats.percentile(Arrays.asList(10L, 20L, 30L, 40L), 85));
        eq("85th percentile of five values is the fifth", 5L, Stats.percentile(Arrays.asList(1L, 2L, 3L, 4L, 5L), 85));
        eq("85th percentile of twenty values is the seventeenth", 17L, Stats.percentile(rng(20), 85));
        eq("50th percentile of ten values is the fifth", 5L, Stats.percentile(rng(10), 50));
        eq("percentile of one value is that value", 7L, Stats.percentile(Arrays.asList(7L), 85));
    }

    static List<Long> rng(int n) { List<Long> l = new ArrayList<>(); for (long i = 1; i <= n; i++) l.add(i); return l; }

    static long waitOf(Stats.Input in, long card, long[] b) { return Stats.waitMs(Stats.replay(in).get(card), b[0], b[1], in.now); }

    static void statsPeriods() {
        Stats.Input in = fx();
        eq("today starts at local midnight", at(14, 0, 0), Stats.bounds(in, Stats.TODAY)[0]);
        eq("today ends at the next local midnight", at(15, 0, 0), Stats.bounds(in, Stats.TODAY)[1]);
        eq("the week starts on Monday", at(9, 0, 0), Stats.bounds(in, Stats.WEEK)[0]);
        eq("the week ends on the next Monday", at(16, 0, 0), Stats.bounds(in, Stats.WEEK)[1]);
        eq("the month starts on the first", at(1, 0, 0), Stats.bounds(in, Stats.MONTH)[0]);
        eq("the month ends on the first of the next month", LocalDateTime.of(2026, 12, 1, 0, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), Stats.bounds(in, Stats.MONTH)[1]);
        eq("all starts at the first event", at(2, 8, 0), Stats.bounds(in, Stats.ALL)[0]);
        Stats.Input sunday = new Stats.Input(at(15, 12, 0), UTC);
        eq("on a Sunday the week began six days earlier", at(9, 0, 0), Stats.bounds(sunday, Stats.WEEK)[0]);
        Stats.Input monday = new Stats.Input(at(9, 0, 0), UTC);
        eq("on a Monday at midnight the week begins that moment", at(9, 0, 0), Stats.bounds(monday, Stats.WEEK)[0]);
        eq("an empty history has an empty first row", 0, Stats.compute(sunday, Stats.ALL).finished);
    }

    static void statsFocus() {
        Stats.Input in = fx();
        Stats.Result w = Stats.compute(in, Stats.WEEK), t = Stats.compute(in, Stats.TODAY), m = Stats.compute(in, Stats.MONTH), a = Stats.compute(in, Stats.ALL);
        eq("focus today", 3300L, t.focusS);
        eq("a session in the week but not today counts only in the week: week", 16_620L, w.focusS);
        eq("a session in the month but not in the week counts only in the month", 19_020L, m.focusS);
        eq("focus of all time", 19_020L, a.focusS);
        eq("a stopped-early session counts its minutes", 720L, Stats.focusMs(in, at(10, 0, 0), at(10, 23, 0)).get(4L) / 1000);
        eq("daily focus: Monday gets the end of the night session, two sessions and the part after midnight", 6000L, w.daily[0]);
        eq("daily focus: Tuesday gets the part of the night session before midnight", 2520L, w.daily[1]);
        eq("an interval across midnight splits between the two days: Wednesday gets the rest", 1800L, w.daily[2]);
        eq("an uncertain session is not in the daily bars", 0L, w.daily[3]);
        eq("daily focus: Friday", 3000L, w.daily[4]);
        eq("daily focus: Saturday", 3300L, w.daily[5]);
        eq("daily focus: Sunday", 0L, w.daily[6]);
        eq("the week has seven bars", 7, w.daily.length);
        eq("the month has thirty bars in November", 30, m.daily.length);
        eq("today and all have no bars", null, t.daily);
        eq("an interval across the start of the week counts only its part inside the week", 900L, Stats.focusMs(in, at(9, 0, 0), at(16, 0, 0)).get(7L) / 1000);
        eq("the same interval whole in the month", 1800L, Stats.focusMs(in, at(1, 0, 0), at(30, 0, 0)).get(7L) / 1000);
        eq("an uncertain session does not count until it is kept: card 7 in the week has only the night session", 900L, Stats.focusMs(in, at(9, 0, 0), at(16, 0, 0)).get(7L) / 1000);

        Stats.Input kept = fx();
        setStatus(kept, 4, "stopped");
        kept.corrections.add(new Stats.Corr(4, 18000, 18000));
        eq("a kept session counts what the clocks measured", 34_620L, Stats.compute(kept, Stats.WEEK).focusS);
        eq("a kept session is in the bar of its day", 18_000L, Stats.compute(kept, Stats.WEEK).daily[3]);

        Stats.Input fixed = fx();
        setStatus(fixed, 4, "stopped");
        fixed.corrections.add(new Stats.Corr(4, 18000, 3600));
        eq("a corrected session counts its corrected length", 20_220L, Stats.compute(fixed, Stats.WEEK).focusS);
        eq("a correction adds its difference at the session's end: the day of the end shows the corrected time", 3600L, Stats.compute(fixed, Stats.WEEK).daily[3]);

        Stats.Input up = fx();
        up.corrections.add(new Stats.Corr(2, 720, 900));
        eq("a correction upwards adds its difference to the week", 16_800L, Stats.compute(up, Stats.WEEK).focusS);
        eq("a correction upwards is in the day the session ended", 2700L, Stats.compute(up, Stats.WEEK).daily[1]);

        Stats.Input night = fx();
        night.corrections.add(new Stats.Corr(3, 3600, 4200));
        eq("a correction of a session that crossed midnight goes to the day it ended: Wednesday", 2400L, Stats.compute(night, Stats.WEEK).daily[2]);
        eq("a correction of a session that crossed midnight leaves the first day alone: Tuesday", 2520L, Stats.compute(night, Stats.WEEK).daily[1]);

        Stats.Input down = fx();
        down.corrections.add(new Stats.Corr(7, 1500, 0));
        eq("a correction downwards takes its difference off", 1800L, Stats.compute(down, Stats.TODAY).focusS);
        Stats.Input neg = new Stats.Input(at(14, 12, 0), UTC);
        sess(neg, 1, 1, "stopwatch", 0, "stopped", 3600, at(10, 23, 30), at(11, 0, 30));
        neg.corrections.add(new Stats.Corr(1, 3600, 0)); // all of it removed; it ended on Wednesday, where only half of it had been counted
        eq("a correction that removes more than the day holds leaves the day at zero, not below", 0L, Stats.compute(neg, Stats.WEEK).daily[2]);
        eq("the day before keeps its half hour", 1800L, Stats.compute(neg, Stats.WEEK).daily[1]);
        eq("the week of that session shows no negative total", 0L, Stats.compute(neg, Stats.WEEK).focusS);

        Stats.Input open = fx();
        open.sessions.add(new Stats.Sess(11, 2, "stopwatch", 0, "active", 0, at(14, 11, 0), 0));
        eq("a session that is still running has no closed interval and adds nothing yet", 3300L, Stats.compute(open, Stats.TODAY).focusS);
        eq("a running session is not counted in the sessions that ended", 1, Stats.compute(open, Stats.TODAY).sessStopwatch);
    }

    static void statsDst() {
        ZoneId z = ZoneId.of("Europe/Warsaw");
        TimeZone tz = TimeZone.getTimeZone("Europe/Warsaw");
        long now = ZonedDateTime.of(2026, 10, 25, 12, 0, 0, 0, z).toInstant().toEpochMilli();
        Stats.Input in = new Stats.Input(now, tz);
        long s = ZonedDateTime.of(2026, 10, 25, 1, 0, 0, 0, z).toInstant().toEpochMilli(), e = ZonedDateTime.of(2026, 10, 25, 4, 0, 0, 0, z).toInstant().toEpochMilli();
        in.sessions.add(new Stats.Sess(1, 1, "stopwatch", 0, "stopped", 14400, s, e));
        in.intervals.add(new Stats.Iv(1, 1, s, e));
        Stats.Result t = Stats.compute(in, Stats.TODAY), w = Stats.compute(in, Stats.WEEK);
        eq("the real length of the interval over the repeated hour is four hours", 4L * 3600, (e - s) / 1000);
        eq("the day the clocks go back is 25 hours long", 25L * H, t.to - t.from);
        eq("the week with the 25-hour day has seven bars", 7, w.daily.length);
        eq("the 25-hour day is one bar: it holds the whole interval", 14_400L, w.daily[6]);
        eq("the week of the clock change is an hour longer than seven times 24 hours", 7 * 24 * H + H, w.to - w.from);
        eq("focus today on the 25-hour day", 14_400L, t.focusS);
    }

    // ---------- adviser ----------
    static Stats.Input mini(long now, int wip) {
        evId = 0;
        Stats.Input in = new Stats.Input(now, UTC);
        in.cols.add(new Stats.Col(1, "Later", "backlog", 0, 0, false));
        in.cols.add(new Stats.Col(2, "Doing", "active", 1, wip, false));
        in.cols.add(new Stats.Col(3, "Waiting", "blocked", 2, 0, false));
        in.cols.add(new Stats.Col(4, "Finished", "done", 3, 0, false));
        return in;
    }

    static Adviser.Note pick(Stats.Input in, String... dismissed) {
        Map<String, String> d = new HashMap<>();
        for (int i = 0; i < dismissed.length; i += 2) d.put(dismissed[i], dismissed[i + 1]);
        return Adviser.pick(in, d);
    }

    static void adviser() {
        long now = at(14, 12, 0);
        Stats.Input over = mini(now, 2);
        for (int i = 1; i <= 3; i++) card(over, i, null, null, at(1, 9, 0), false, 2, i);
        Adviser.Note n1 = pick(over);
        eq("a Doing column over its limit gets the note of rule 1", 1, n1 == null ? 0 : n1.rule);
        eq("rule 1 is about no card", 0L, n1.card);
        String day = "" + Calm.dayStart(now, UTC);
        eq("rule 1 is quiet for the rest of the day after Not now", null, pick(over, "adv:1:0", day));
        eq("rule 1 comes back the next day", 1, pick(over, "adv:1:0", "" + (Calm.dayStart(now, UTC) - D)).rule);
        Stats.Input atLimit = mini(now, 3);
        for (int i = 1; i <= 3; i++) card(atLimit, i, null, null, at(1, 9, 0), false, 2, i);
        eq("a Doing column exactly at its limit gets no note", null, pick(atLimit));
        Stats.Input noLimit = mini(now, 0);
        for (int i = 1; i <= 5; i++) card(noLimit, i, null, null, at(1, 9, 0), false, 2, i);
        eq("a Doing column with no limit never gets the note", null, pick(noLimit));

        // rule 2: three sessions on two days, on a leaf that is still open
        Stats.Input r2 = mini(now, 0);
        card(r2, 1, null, null, at(1, 9, 0), false, 2, 0);
        cr(r2, 1, at(1, 9, 0), 2);
        sess(r2, 1, 1, "countdown", 600, "stopped", 600, at(12, 9, 0), at(12, 9, 10));
        sess(r2, 2, 1, "countdown", 600, "done", 600, at(13, 9, 0), at(13, 9, 10));
        eq("two sessions on two days are not enough", null, pick(r2));
        sess(r2, 3, 1, "countdown", 600, "done", 600, at(13, 15, 0), at(13, 15, 10));
        Adviser.Note n2 = pick(r2);
        eq("three sessions on two days on an open card get the note of rule 2", 2, n2 == null ? 0 : n2.rule);
        eq("rule 2 is about that card", 1L, n2.card);
        eq("rule 2 stays quiet after Not now while nothing changed", null, pick(r2, "adv:2:1", "3"));
        sess(r2, 4, 1, "countdown", 600, "done", 600, at(14, 9, 0), at(14, 9, 10));
        eq("rule 2 comes back after one more session", 2, pick(r2, "adv:2:1", "3").rule);
        Stats.Input oneDay = mini(now, 0);
        card(oneDay, 1, null, null, at(1, 9, 0), false, 2, 0);
        for (int i = 1; i <= 3; i++) sess(oneDay, i, 1, "countdown", 600, "done", 600, at(13, 8 + i, 0), at(13, 8 + i, 10));
        eq("three sessions on one day are not enough", null, pick(oneDay));
        Stats.Input fin2 = mini(now, 0);
        card(fin2, 1, null, null, at(1, 9, 0), false, 4, 0);
        sess(fin2, 1, 1, "countdown", 600, "done", 600, at(12, 9, 0), at(12, 9, 10));
        sess(fin2, 2, 1, "countdown", 600, "done", 600, at(13, 9, 0), at(13, 9, 10));
        sess(fin2, 3, 1, "countdown", 600, "done", 600, at(13, 15, 0), at(13, 15, 10));
        eq("a finished card is never advised", null, pick(fin2));
        Stats.Input unc = mini(now, 0);
        card(unc, 1, null, null, at(1, 9, 0), false, 2, 0);
        sess(unc, 1, 1, "stopwatch", 0, "uncertain", 600, at(12, 9, 0), at(12, 9, 10));
        sess(unc, 2, 1, "countdown", 600, "done", 600, at(13, 9, 0), at(13, 9, 10));
        sess(unc, 3, 1, "countdown", 600, "done", 600, at(13, 15, 0), at(13, 15, 10));
        eq("an uncertain session is not one of the three", null, pick(unc));

        // rule 3: seven days in Waiting
        Stats.Input r3 = mini(at(20, 10, 0), 0);
        card(r3, 1, null, null, at(1, 9, 0), false, 3, 0);
        cr(r3, 1, at(1, 9, 0), 1); mv(r3, 1, at(13, 10, 0), 3, "Waiting for Bob");
        Adviser.Note n3 = pick(r3);
        eq("seven days in Waiting get the note of rule 3", 3, n3 == null ? 0 : n3.rule);
        eq("rule 3 knows what the card waits on", "Waiting for Bob", n3.reason);
        eq("rule 3 stays quiet after Not now while the card stays in Waiting", null, pick(r3, "adv:3:1", "" + at(13, 10, 0)));
        Stats.Input r3b = mini(at(20, 9, 59), 0);
        card(r3b, 1, null, null, at(1, 9, 0), false, 3, 0);
        cr(r3b, 1, at(1, 9, 0), 1); mv(r3b, 1, at(13, 10, 0), 3);
        eq("one minute short of seven days gets no note", null, pick(r3b));
        Stats.Input r3c = mini(at(20, 10, 0), 0);
        card(r3c, 1, null, null, at(1, 9, 0), false, 3, 0);
        cr(r3c, 1, at(1, 9, 0), 1); mv(r3c, 1, at(10, 10, 0), 3); mv(r3c, 1, at(13, 10, 0), 1); mv(r3c, 1, at(14, 10, 0), 3);
        eq("the days in Waiting count from the last time the card entered it", null, pick(r3c));

        // rule 4: older than the 85th percentile of cycle times (five finished leaves of 1 to 5 days)
        Stats.Input r4 = mini(at(30, 12, 0), 0);
        for (int i = 1; i <= 5; i++) {
            card(r4, i, null, null, at(1, 9, 0), false, 4, i);
            cr(r4, i, at(1, 9, 0), 1); mv(r4, i, at(2, 0, 0), 2); mv(r4, i, at(2, 0, 0) + i * D, 4);
        }
        card(r4, 6, null, null, at(1, 9, 0), false, 2, 0);
        cr(r4, 6, at(1, 9, 0), 1); mv(r4, 6, at(24, 12, 0), 2);
        Adviser.Note n4 = pick(r4);
        eq("a leaf open for six days with a percentile of five days gets the note of rule 4", 4, n4 == null ? 0 : n4.rule);
        eq("rule 4 is about that leaf", 6L, n4.card);
        eq("rule 4 stays quiet after Not now", null, pick(r4, "adv:4:6", "" + at(24, 12, 0)));
        Stats.Input r4eq = mini(at(29, 12, 0), 0);
        for (int i = 1; i <= 5; i++) {
            card(r4eq, i, null, null, at(1, 9, 0), false, 4, i);
            cr(r4eq, i, at(1, 9, 0), 1); mv(r4eq, i, at(2, 0, 0), 2); mv(r4eq, i, at(2, 0, 0) + i * D, 4);
        }
        card(r4eq, 6, null, null, at(1, 9, 0), false, 2, 0);
        cr(r4eq, 6, at(1, 9, 0), 1); mv(r4eq, 6, at(24, 12, 0), 2);
        eq("a leaf exactly as old as the percentile gets no note", null, pick(r4eq));
        Stats.Input r4few = mini(at(30, 12, 0), 0);
        for (int i = 1; i <= 4; i++) {
            card(r4few, i, null, null, at(1, 9, 0), false, 4, i);
            cr(r4few, i, at(1, 9, 0), 1); mv(r4few, i, at(2, 0, 0), 2); mv(r4few, i, at(2, 0, 0) + i * D, 4);
        }
        card(r4few, 6, null, null, at(1, 9, 0), false, 2, 0);
        cr(r4few, 6, at(1, 9, 0), 1); mv(r4few, 6, at(24, 12, 0), 2);
        eq("with only four finished cards there is no percentile and no note", null, pick(r4few));

        // rule 5: every step finished
        Stats.Input r5 = mini(now, 0);
        card(r5, 1, null, null, at(1, 9, 0), false, 2, 0);
        card(r5, 2, 1L, null, at(1, 9, 0), false, 4, 0);
        card(r5, 3, 1L, null, at(1, 9, 0), false, 4, 1);
        Adviser.Note n5 = pick(r5);
        eq("a parent whose steps are all finished gets the note of rule 5", 5, n5 == null ? 0 : n5.rule);
        eq("rule 5 is about the parent", 1L, n5.card);
        eq("rule 5 stays quiet after Not now", null, pick(r5, "adv:5:1", "2"));
        Stats.Input r5o = mini(now, 0);
        card(r5o, 1, null, null, at(1, 9, 0), false, 2, 0);
        card(r5o, 2, 1L, null, at(1, 9, 0), false, 4, 0);
        card(r5o, 3, 1L, null, at(1, 9, 0), false, 1, 1);
        eq("a parent with an open step gets no note", null, pick(r5o));
        Stats.Input r5d = mini(now, 0);
        card(r5d, 1, null, null, at(1, 9, 0), false, 4, 0);
        card(r5d, 2, 1L, null, at(1, 9, 0), false, 4, 0);
        eq("a parent that is finished already gets no note", null, pick(r5d));

        // one note at a time: finishing first, then what is stuck
        Stats.Input both = mini(at(20, 10, 0), 2);
        card(both, 1, null, null, at(1, 9, 0), false, 2, 0);
        card(both, 2, 1L, null, at(1, 9, 0), false, 4, 0);
        card(both, 3, null, null, at(1, 9, 0), false, 2, 1);
        card(both, 4, null, null, at(1, 9, 0), false, 2, 2);
        card(both, 5, null, null, at(1, 9, 0), false, 3, 0);
        cr(both, 5, at(1, 9, 0), 1); mv(both, 5, at(10, 10, 0), 3);
        eq("rule 5 comes before rule 3", 5, pick(both).rule);
        eq("after rule 5 is dismissed the next one is rule 3", 3, pick(both, "adv:5:1", "1").rule);
        eq("after rules 5 and 3 are dismissed rule 1 is left", 1, pick(both, "adv:5:1", "1", "adv:3:5", "" + at(10, 10, 0)).rule);
        eq("when everything is dismissed there is no note", null, pick(both, "adv:5:1", "1", "adv:3:5", "" + at(10, 10, 0), "adv:1:0", "" + Calm.dayStart(at(20, 10, 0), UTC)));
        eq("an archived card is never advised", null, pick(archivedOnly()));
    }

    static Stats.Input archivedOnly() {
        Stats.Input in = mini(at(20, 10, 0), 1);
        card(in, 1, null, null, at(1, 9, 0), true, 2, 0);
        card(in, 2, null, null, at(1, 9, 0), true, 2, 1);
        return in;
    }

    // ---------- backup ----------
    static Backup.Snap sample() {
        Backup.Snap s = new Backup.Snap();
        s.schema = 3; s.app = "0.2.0-alpha6"; s.exported = "2026-11-30T14:05:09+01:00"; s.exportedMs = 1_795_000_000_000L;
        table(s, "boards", cols("id", "name", "ord", "created"), row(1L, "My board", 0L, 1000L));
        table(s, "families", cols("id", "name", "colour", "created"), row(1L, "Plan \"the\" trip 🙂 \\ /", 0L, 2000L));
        table(s, "columns", cols("id", "board_id", "name", "role", "ord", "wip_limit", "archived"),
                row(1L, 1L, "Later", "backlog", 0L, null, 0L), row(2L, 1L, "Doing", "active", 1L, 3L, 0L), row(3L, 1L, "Finished", "done", 2L, null, 0L));
        table(s, "cards", cols("id", "board_id", "column_id", "rank", "parent_id", "family_id", "title", "note", "created", "started", "done", "archived", "next_step"),
                row(1L, 1L, 2L, 0L, null, 1L, "Zażółć gęślą jaźń", "line 1\nline 2\ttab \u0001 end", 3000L, 3500L, null, 0L, "call \"Anna\""),
                row(2L, 1L, 1L, 0L, 1L, 1L, "Step", "", 3100L, null, null, 0L, null));
        table(s, "card_events", cols("id", "card_id", "at", "type", "from_col", "to_col", "from_rank", "to_rank", "info"),
                row(1L, 1L, 3000L, "create", null, 1L, null, 0L, null), row(2L, 1L, 3500L, "move", 1L, 2L, 0L, 0L, "Waiting for Ola, \"soon\""));
        table(s, "work_sessions", cols("id", "card_id", "mode", "planned_s", "started_wall", "run_since_wall", "active_s", "ended_wall", "status", "note", "run_wall", "run_elapsed", "boot_count", "last_seen_wall"),
                row(1L, 1L, "countdown", 1500L, 4000L, null, 60L, 64000L, "stopped", null, null, null, null, 64000L));
        table(s, "work_intervals", cols("id", "session_id", "start_wall", "end_wall", "secs"), row(1L, 1L, 4000L, 64000L, 60L));
        table(s, "session_corrections", cols("id", "session_id", "at", "old_active_s", "new_active_s", "reason"), row(1L, 1L, 70000L, 60L, 120L, "My real time"));
        table(s, "prefs", cols("k", "v"), row("adv:1:0", "1795000000000"), row("big", "" + Long.MAX_VALUE), row("neg", null), row("pi", "3.14"));
        s.tables.get("prefs").rows.add(row("dbl", 0.1));
        s.tables.get("prefs").rows.add(row("minus", -5L));
        return s;
    }

    static List<String> cols(String... c) { return Arrays.asList(c); }
    static List<Object> row(Object... v) { return new ArrayList<>(Arrays.asList(v)); }
    @SafeVarargs static void table(Backup.Snap s, String name, List<String> cols, List<Object>... rows) {
        Backup.Table t = new Backup.Table(cols);
        for (List<Object> r : rows) t.rows.add(r);
        s.tables.put(name, t);
    }

    static String bad(Backup.Snap s) { return Backup.check(s, 4); }

    static void backup() {
        Backup.Snap s = sample();
        String json = Backup.write(s);
        Backup.Snap back = null;
        try { back = Backup.read(json); } catch (Exception e) { System.out.println("backup read failed: " + e.getMessage()); }
        eq("a backup read back has the same tables", s.tables, back == null ? null : back.tables);
        eq("a backup read back has the same schema version", 3, back == null ? 0 : back.schema);
        eq("a backup read back has the same app version", "0.2.0-alpha6", back == null ? null : back.app);
        eq("a backup read back has the same export time", 1_795_000_000_000L, back == null ? 0L : back.exportedMs);
        eq("a backup read back has the same ISO export time", "2026-11-30T14:05:09+01:00", back == null ? null : back.exported);
        eq("a backup written again is the same text (round trip)", json, back == null ? null : Backup.write(back));
        eq("a sound backup passes the check", null, bad(back));
        eq("the largest whole number survives", Long.MAX_VALUE, Long.parseLong((String) back.tables.get("prefs").rows.get(1).get(1)));
        eq("a decimal survives", 0.1, back.tables.get("prefs").rows.get(4).get(1));
        eq("a negative number survives", -5L, back.tables.get("prefs").rows.get(5).get(1));
        eq("an empty text and a null stay different", null, back.tables.get("cards").rows.get(1).get(12));
        eq("an empty note stays an empty note", "", back.tables.get("cards").rows.get(1).get(7));
        eq("quotes, newlines, tabs, control characters and Polish letters survive", "line 1\nline 2\ttab \u0001 end", back.tables.get("cards").rows.get(0).get(7));
        eq("an emoji survives", "Plan \"the\" trip 🙂 \\ /", back.tables.get("families").rows.get(0).get(1));
        eq("a backup with a byte order mark in front is read", 3, readOrNull("﻿" + json).schema);

        eq("a file that is not JSON is refused", true, refused("this is not json"));
        eq("an empty object is not a backup", true, refused("{}"));
        eq("a list is not a backup", true, refused("[1,2,3]"));
        eq("a backup cut in the middle is refused", true, refused(json.substring(0, json.length() / 2)));
        eq("text after the end is refused", true, refused(json + " x"));
        eq("a row of the wrong length is refused", true, refused(json.replace("[1,1,\"Later\"", "[1,\"Later\"")));
        eq("a table that is not a table is refused", true, refused("{\"format\":\"little-kanban-backup\",\"schema\":3,\"tables\":{\"cards\":5}}"));
        eq("a file of another program is refused", true, refused("{\"format\":\"other\",\"schema\":3,\"tables\":{}}"));

        Backup.Snap newer = sample(); newer.schema = 5;
        eq("a backup of a newer schema is refused", true, bad(newer) != null && bad(newer).contains("newer"));
        Backup.Snap older = sample(); older.schema = 1;
        eq("a backup of an older schema is accepted", null, bad(older));
        Backup.Snap noNext = sample(); // an old file has no next_step column: the restore leaves it empty
        Backup.Table c = noNext.tables.get("cards"); int k = c.cols.indexOf("next_step");
        Backup.Table c2 = new Backup.Table(new ArrayList<>(c.cols)); c2.cols.remove(k);
        for (List<Object> r : c.rows) { List<Object> r2 = new ArrayList<>(r); r2.remove(k); c2.rows.add(r2); }
        noNext.tables.put("cards", c2);
        eq("a backup from before the first-step column is accepted", null, bad(noNext));
        Backup.Snap unk = sample(); unk.tables.put("secrets", new Backup.Table(cols("id")));
        eq("a table this version does not know is refused", true, bad(unk) != null);
        Backup.Snap unkc = sample(); unkc.tables.get("boards").cols.set(1, "nickname");
        eq("a column this version does not know is refused", true, bad(unkc) != null);

        Backup.Snap dup = sample(); dup.tables.get("cards").rows.add(row(1L, 1L, 1L, 5L, null, null, "Twin", "", 1L, null, null, 0L, null));
        eq("two cards with the same id are refused", true, bad(dup) != null);
        Backup.Snap noParent = sample(); noParent.tables.get("cards").rows.get(1).set(4, 99L);
        eq("a step whose parent is missing is refused", true, bad(noParent) != null);
        Backup.Snap noCol = sample(); noCol.tables.get("cards").rows.get(0).set(2, 42L);
        eq("a card in a missing column is refused", true, bad(noCol) != null);
        Backup.Snap noFam = sample(); noFam.tables.get("cards").rows.get(0).set(5, 7L);
        eq("a card of a missing family is refused", true, bad(noFam) != null);
        Backup.Snap noCardEv = sample(); noCardEv.tables.get("card_events").rows.get(0).set(1, 77L);
        eq("an event of a missing card is refused", true, bad(noCardEv) != null);
        Backup.Snap noSess = sample(); noSess.tables.get("work_intervals").rows.get(0).set(1, 5L);
        eq("an interval of a missing session is refused", true, bad(noSess) != null);
        Backup.Snap noSess2 = sample(); noSess2.tables.get("session_corrections").rows.get(0).set(1, 5L);
        eq("a correction of a missing session is refused", true, bad(noSess2) != null);
        Backup.Snap noBoard = sample(); noBoard.tables.get("columns").rows.get(0).set(1, 9L);
        eq("a column of a missing board is refused", true, bad(noBoard) != null);
        Backup.Snap twoOpen = sample();
        twoOpen.tables.get("work_sessions").rows.get(0).set(8, "active");
        twoOpen.tables.get("work_sessions").rows.add(row(2L, 1L, "stopwatch", null, 5000L, null, 0L, null, "paused", null, null, null, null, null));
        eq("two sessions running at once are refused", true, bad(twoOpen) != null);
        Backup.Snap oneOpen = sample(); oneOpen.tables.get("work_sessions").rows.get(0).set(8, "active");
        eq("one session running is fine", null, bad(oneOpen));
        Backup.Snap loop = sample(); loop.tables.get("cards").rows.get(0).set(4, 2L);
        eq("steps of each other in a circle are refused", true, bad(loop) != null);
        Backup.Snap self = sample(); self.tables.get("cards").rows.get(0).set(4, 1L);
        eq("a card that is its own step is refused", true, bad(self) != null);
        Backup.Snap role = sample(); role.tables.get("columns").rows.get(0).set(3, "Do Now");
        eq("a column with an unknown role is refused", true, bad(role) != null);
        Backup.Snap noBoards = sample(); noBoards.tables.put("boards", new Backup.Table(cols("id", "name", "ord", "created")));
        eq("a backup with no board is refused", true, bad(noBoards) != null);
        Backup.Snap noColumns = sample(); noColumns.tables.put("columns", new Backup.Table(cols("id", "board_id", "name", "role", "ord", "wip_limit", "archived")));
        eq("a backup with a board but no columns is refused", true, bad(noColumns) != null);
        eq("the number of cards is known for the question", 2, sample().count("cards"));
    }

    static Backup.Snap readOrNull(String j) { try { return Backup.read(j); } catch (Exception e) { return null; } }
    static boolean refused(String j) { try { Backup.read(j); return false; } catch (Exception e) { return true; } }

    // ---------- exports ----------
    static void export() {
        TimeZone w = TimeZone.getTimeZone("Europe/Warsaw");
        eq("a winter time is written with its +01:00 offset", "2023-11-14T23:13:20+01:00", Export.iso(1_700_000_000_000L, w));
        eq("a summer time is written with its +02:00 offset", "2024-07-03T11:46:40+02:00", Export.iso(1_720_000_000_000L, w));
        eq("a time in UTC is written with the Z of a zero offset", "2023-11-14T22:13:20Z", Export.iso(1_700_000_000_000L, TimeZone.getTimeZone("UTC")));
        eq("milliseconds are dropped", "2023-11-14T23:13:20+01:00", Export.iso(1_700_000_000_999L, w));
        eq("no time is an empty cell", "", Export.iso(0, w));
        eq("a plain cell stays as it is", "Zażółć", Export.cell("Zażółć"));
        eq("a cell with a comma is quoted", "\"a,b\"", Export.cell("a,b"));
        eq("a cell with a quote doubles it", "\"say \"\"hi\"\"\"", Export.cell("say \"hi\""));
        eq("a cell with a line break is quoted", "\"a\nb\"", Export.cell("a\nb"));
        eq("an empty value is an empty cell", "", Export.cell(null));
        eq("a UTF-8 file keeps Polish letters", "Zażółć gęślą jaźń", new String("Zażółć gęślą jaźń".getBytes(java.nio.charset.StandardCharsets.UTF_8), java.nio.charset.StandardCharsets.UTF_8));

        Stats.Input in = fx();
        in.now = at(14, 12, 0);
        String sc = Export.sessionsCsv(in);
        String[] lines = sc.split("\r\n");
        eq("the sessions file has a header and ten sessions", 11, lines.length);
        eq("the sessions header", "session_id,card_id,card,mode,planned_s,started,ended,active_s,status,correction_s,memo", lines[0]);
        eq("a session line has the title, ISO times with an offset and the status", "2,4,Draft,countdown,1500,2026-11-10T14:00:00Z,2026-11-10T14:12:00Z,720,stopped,0,", lines[2]);
        eq("a stopwatch has no planned seconds", "3,5,Review,stopwatch,,2026-11-10T23:30:00Z,2026-11-11T00:30:00Z,3600,stopped,0,", lines[3]);
        String ic = Export.intervalsCsv(in);
        eq("the intervals file has a header and ten rows", 11, ic.split("\r\n").length);
        eq("an interval line has its length in seconds", "2,2,4,Draft,2026-11-10T14:00:00Z,2026-11-10T14:12:00Z,720", ic.split("\r\n")[2]);
        String ec = Export.eventsCsv(in);
        eq("the events file has a header and one line per event", in.events.size() + 1, ec.split("\r\n").length);
        eq("the events header", "event_id,card_id,card,at,type,from_column,to_column,from_rank,to_rank,info", ec.split("\r\n")[0]);
        eq("an event line names the column it entered", "1,1,Reopened,2026-11-03T09:00:00Z,create,,Later,,,", ec.split("\r\n")[1]);
        Stats.Input q = fx();
        q.corrections.add(new Stats.Corr(2, 720, 900));
        eq("a correction shows in the sessions file as its difference", true, Export.sessionsCsv(q).contains("stopped,180,\r\n"));

        eq("a title that starts with = gets a leading apostrophe", "'=1+1", Export.safe("=1+1"));
        eq("a title that starts with + gets a leading apostrophe", "'+49 123", Export.safe("+49 123"));
        eq("a title that starts with - gets a leading apostrophe", "'-2+3", Export.safe("-2+3"));
        eq("a title that starts with @ gets a leading apostrophe", "'@SUM(A1)", Export.safe("@SUM(A1)"));
        eq("an ordinary title is not changed", "Write draft", Export.safe("Write draft"));
        eq("an equals sign inside a title is not changed", "Plan A = B", Export.safe("Plan A = B"));
        eq("an empty text is not changed", "", Export.safe(""));
        Stats.Input fz = fx();
        card(fz, 99, null, null, at(3, 9, 0), false, 2, 9, "=HYPERLINK(\"http://x\",\"click\")");
        cr(fz, 99, at(3, 9, 0), 2);
        sess(fz, 99, 99, "countdown", 600, "stopped", 300, at(3, 10, 0), at(3, 10, 5));
        fz.corrections.add(new Stats.Corr(99, 300, 180));
        eq("a formula title is written with its apostrophe in the sessions file and the quotes are doubled", true, Export.sessionsCsv(fz).contains(",\"'=HYPERLINK(\"\"http://x\"\",\"\"click\"\")\",countdown,"));
        eq("a formula title is written with its apostrophe in the events file", true, Export.eventsCsv(fz).contains(",\"'=HYPERLINK("));
        eq("a negative number is not a text cell and stays as it is", true, Export.sessionsCsv(fz).contains(",stopped,-120,\r\n"));

        Stats.Result week = Stats.compute(in, Stats.WEEK);
        String md = Export.markdown(in, week, "My board", "0.2.0-alpha6");
        eq("the Markdown starts with the board name", true, md.startsWith("# My board\n"));
        eq("the Markdown names the app version", true, md.contains("by Little Kanban 0.2.0-alpha6."));
        eq("the Markdown has this week's first row", true, md.contains("## This week (2026-11-09 to 2026-11-15)"));
        eq("the Markdown first row: focus time", true, md.contains("- Focus time: 4 h 37 min\n"));
        eq("the Markdown first row: finished", true, md.contains("- Finished: 6\n"));
        eq("the Markdown first row: doing now", true, md.contains("- Doing now: 3\n"));
        eq("the Markdown first row: waiting now", true, md.contains("- Waiting now: 1\n"));
        eq("the Markdown first row: median cycle time with n", true, md.contains("- Median cycle time: 2 d 6 h (n = 5)\n"));
        eq("the Markdown lists the columns with their card counts", true, md.contains("## Doing (3)\n"));
        eq("the Markdown lists a parent with its progress", true, md.contains("1. Report\n   - Family: Report\n   - Steps finished: 2/3\n"));
        eq("the Markdown lists the families with progress", true, md.contains("## Families\n\n- Report: 2/3 steps finished\n"));
        eq("the Markdown leaves archived cards out", false, md.contains("Archived finished"));
        in.cards.set(1, new Stats.Card(2, null, null, at(3, 9, 30), false, 2, 1, "Reopened and left open", "first line\nsecond line", "write the intro"));
        String md2 = Export.markdown(in, week, "My board", "x");
        eq("the Markdown shows a first step", true, md2.contains("   - First step: write the intro\n"));
        eq("the Markdown shows a note and indents its second line", true, md2.contains("   - Note: first line\n     second line\n"));
        eq("the Markdown never says done", false, md2.toLowerCase().contains("done"));
    }

    // ---------- the next step of a parent ----------
    static void nextStep() {
        java.util.List<Family.Node> t = T.tree(1, null, false, 2, 1L, true, 3, 1L, false, 4, 1L, false);
        eq("the next step is the first step that is not finished", 3L, Family.firstOpenLeaf(t, 1));
        eq("with every step finished there is no next step", -1L, Family.firstOpenLeaf(T.tree(1, null, false, 2, 1L, true, 3, 1L, true), 1));
        eq("a card with no steps has no next step", -1L, Family.firstOpenLeaf(t, 3));
        java.util.List<Family.Node> deep = T.tree(1, null, false, 2, 1L, false, 3, 1L, false, 4, 2L, true, 5, 2L, false);
        eq("a step that was split again is passed over for its own first open step", 5L, Family.firstOpenLeaf(deep, 1));
        eq("the steps are taken in the order of the list", 3L, Family.firstOpenLeaf(T.tree(1, null, false, 3, 1L, false, 2, 1L, false), 1));
    }

    private static void eq(String name, Object want, Object got) { T.eq(name, want, got); }
}
