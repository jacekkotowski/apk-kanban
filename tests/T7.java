package pl.littlekanban;

import java.util.Arrays;
import java.util.TimeZone;

/** Phase C checks (v0.3): when the weekly review shows (Review.due) and what its first pages list. Answers are written by hand. */
final class T7 {
    private T7() {}

    static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    static final long H = 3_600_000L, D = 24 * H;
    static final long MON = T6.DAY, SUN = MON - D, TUE = MON + D, WED = MON + 2 * D; // 2026-12-07 is a Monday
    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }

    static void run() { due(); dst(); week(); lists(); }

    static void due() {
        eq("the weekday of a Sunday is 0", 0, Review.weekday(SUN + 5 * H, UTC));
        eq("the weekday of a Saturday is 6", 6, Review.weekday(SUN - H, UTC));
        eq("the review shows on the review day", true, Review.due(SUN + 10 * H, UTC, 0, 0, 0));
        eq("the review shows on the day after", true, Review.due(MON + 10 * H, UTC, 0, 0, 0));
        eq("the review does not show two days after", false, Review.due(TUE + 10 * H, UTC, 0, 0, 0));
        eq("the review does not show the day before", false, Review.due(SUN - D + 10 * H, UTC, 0, 0, 0));
        eq("a review day of Saturday also shows on the Sunday after it", true, Review.due(SUN + 10 * H, UTC, 6, 0, 0));
        eq("a review day of Saturday does not show on the Monday", false, Review.due(MON + 10 * H, UTC, 6, 0, 0));
        eq("the review day is the day of the week, so a Wednesday review shows on Wednesday", true, Review.due(WED + H, UTC, 3, 0, 0));
        eq("a review done 3 days ago is not due again", false, Review.due(MON + 10 * H, UTC, 0, MON + 10 * H - 3 * D, 0));
        eq("a review done exactly 5 days ago is not yet more than 5 days old", false, Review.due(MON + 10 * H, UTC, 0, MON + 10 * H - 5 * D, 0));
        eq("a review done 5 days and 1 minute ago is due", true, Review.due(MON + 10 * H, UTC, 0, MON + 10 * H - 5 * D - 60_000L, 0));
        eq("a review done a week ago is due", true, Review.due(SUN + 10 * H, UTC, 0, SUN - 6 * D, 0));
        eq("Not now today hides the line", false, Review.due(SUN + 10 * H, UTC, 0, 0, SUN));
        eq("Not now at the day start of today hides it all day, even at 23:59", false, Review.due(SUN + 24 * H - 1, UTC, 0, 0, SUN));
        eq("Not now of yesterday does not hide the line today", true, Review.due(MON + H, UTC, 0, 0, SUN));
        eq("Not now just before midnight is over at midnight", true, Review.due(MON, UTC, 0, 0, SUN));
        eq("the last moment before the review day does not show it", false, Review.due(SUN - 1, UTC, 0, 0, 0));
        eq("the first moment of the review day shows it", true, Review.due(SUN, UTC, 0, 0, 0));
        eq("the last moment of the day after shows it", true, Review.due(TUE - 1, UTC, 0, 0, 0));
        eq("the first moment two days after does not", false, Review.due(TUE, UTC, 0, 0, 0));
        eq("when the review is off it never shows", false, Review.due(SUN + 10 * H, UTC, Review.OFF, 0, 0));
        eq("a review day outside 0 to 6 counts as off", false, Review.due(SUN + 10 * H, UTC, 7, 0, 0));
    }

    static void dst() {
        // New York, Sunday 8 March 2026: the clocks go forward at 02:00, the day has 23 hours
        TimeZone ny = TimeZone.getTimeZone("America/New_York");
        long start = Calm.dayStart(1_773_000_000_000L, ny); // 2026-03-08 20:00 UTC is 16:00 local that Sunday
        eq("the short Sunday has 23 hours", 23 * H, Calm.dayEnd(start, ny) - start);
        eq("the short day is a Sunday", 0, Review.weekday(start + 12 * H, ny));
        eq("on the 23 hour Sunday the review shows at its last minute", true, Review.due(Calm.dayEnd(start, ny) - 60_000L, ny, 0, 0, 0));
        eq("on the 23 hour Sunday Not now of that day holds until its end", false, Review.due(Calm.dayEnd(start, ny) - 60_000L, ny, 0, 0, start));
        eq("at the end of the 23 hour Sunday the Monday shows it again", true, Review.due(Calm.dayEnd(start, ny), ny, 0, 0, start));
        eq("the Monday after the short Sunday is still the day after", 1, Review.weekday(Calm.dayEnd(start, ny), ny));
        eq("the Tuesday after the short Sunday does not show it", false, Review.due(Calm.dayEnd(Calm.dayEnd(start, ny), ny), ny, 0, 0, 0));
        // the same instant is a different weekday in another zone
        TimeZone tokyo = TimeZone.getTimeZone("Asia/Tokyo");
        eq("a Saturday evening in UTC is already Sunday in Tokyo", 0, Review.weekday(SUN - 3 * H, tokyo));
        eq("so the review shows there", true, Review.due(SUN - 3 * H, tokyo, 0, 0, 0));
        eq("and not in UTC", false, Review.due(SUN - 3 * H, UTC, 0, 0, 0));
    }

    static void week() {
        Stats.Input in = T5.fx();
        Review.Week w = Review.week(in);
        eq("the week lists the six leaves finished since Monday, the latest first", Arrays.asList("Today", "Review", "Never started", "Draft", "Reopened", "Archived finished"), w.titles);
        eq("the list is as long as the finished number of the statistics", Stats.compute(in, Stats.WEEK).finished, w.titles.size());
        eq("the week's focus is the number of the statistics: 4 h 37 min", 16_620L, w.focusS);
        eq("a card reopened and left open is not in the list", false, w.titles.contains("Reopened and left open"));
        eq("a parent is not in the list", false, w.titles.contains("Report"));
        eq("an earlier week's card is not in the list", false, w.titles.contains("Earlier this month"));
        Stats.Input none = new Stats.Input(T5.at(15, 12, 0), T5.UTC);
        eq("an empty week has no titles", 0, Review.week(none).titles.size());
        eq("an empty week has no focus", 0L, Review.week(none).focusS);
    }

    static String ids(java.util.List<Review.Item> l) { StringBuilder b = new StringBuilder(); for (Review.Item i : l) b.append(i.id).append(','); return b.toString(); }

    static void lists() {
        Stats.Input in = T5.fx();
        Review.Data d = Review.data(in);
        eq("Waiting lists the card that waits", "11,", ids(d.waiting));
        eq("a waiting card has its reason", "Waiting for Bob", d.waiting.get(0).reason);
        eq("a card waiting since yesterday 10:00 has waited 1 day at noon today", 1, d.waiting.get(0).days);
        eq("Doing lists its cards in the order of the column", "3,2,7,", ids(d.doing));
        eq("Later lists the one card of Later", "6,", ids(d.later));
        eq("nothing is Someday after two weeks", 0, d.someday.size());
        Stats.Input late = T5.fx();
        late.now = T5.at(14, 12, 0) + 40 * T5.D;
        Review.Data l = Review.data(late);
        eq("after 40 days the card of Later is Someday", "6,", ids(l.someday));
        eq("a Someday card is flagged", true, l.someday.get(0).someday);
        eq("a Someday card is still in the pick list", "6,", ids(l.later));
        late.cards.add(new Stats.Card(20, null, null, late.now - T5.D, false, 1, 5, "Fresh", "", null));
        Review.Data l2 = Review.data(late);
        eq("in the pick list the fresh card comes before the Someday card", "20,6,", ids(l2.later));
        eq("the Someday page lists only the Someday card", "6,", ids(l2.someday));
        late.cards.add(new Stats.Card(21, null, null, late.now - 90 * T5.D, true, 1, 6, "Archived", "", null));
        eq("an archived card is not listed", "20,6,", ids(Review.data(late).later));
    }
}
