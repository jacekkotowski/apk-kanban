package pl.littlekanban;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/** Phase B checks (v0.3): what is shared becomes a card (Capture); free time from calendar times (Free). Answers are written by hand. */
final class T6 {
    private T6() {}

    static final long MIN = 60_000L, H = 3_600_000L;
    // a fixed day in UTC: now is 10:07 on 2026-12-07, the day ends at midnight, tomorrow 09:00 is 33 hours after the day start
    static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    static final long DAY = 1_796_601_600_000L; // 2026-12-07 00:00 UTC
    static final long NOW = DAY + 10 * H + 7 * MIN, END = DAY + 24 * H, TOM9 = DAY + 33 * H;

    static void run() { capture(); free(); }

    static long at(int h, int m) { return DAY + h * H + m * MIN; }
    static List<long[]> L(long... v) { List<long[]> l = new ArrayList<>(); for (int i = 0; i + 1 < v.length; i += 2) l.add(new long[]{v[i], v[i + 1]}); return l; }
    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }
    static void ok(String n, boolean c) { T.eq(n, true, c); }

    static void capture() {
        Capture c = Capture.from("Good article", "https://example.com/a\nread later");
        eq("the subject is the title", "Good article", c.title);
        eq("the shared text becomes the note", "https://example.com/a\nread later", c.note);
        c = Capture.from(null, "Buy stamps");
        eq("with no subject the first line of the text is the title", "Buy stamps", c.title);
        eq("a one line text leaves an empty note", "", c.note);
        c = Capture.from("", "\n\n  Call Ann  \nabout the roof\nhttp://x.y");
        eq("blank lines and spaces before the first line are skipped", "Call Ann", c.title);
        eq("the remaining lines of the text are the note", "about the roof\nhttp://x.y", c.note);
        c = Capture.from("\n  \nTitle line\nmore subject", "body");
        eq("the first non-empty line of the subject is the title", "Title line", c.title);
        eq("the rest of the subject comes before the text in the note", "more subject\nbody", c.note);
        c = Capture.from("Same", "Same");
        eq("a text equal to the title is not repeated in the note", "", c.note);
        c = Capture.from(null, "one\r\ntwo\r\nthree");
        eq("Windows line ends are understood", "two\nthree", c.note);
        StringBuilder sb = new StringBuilder(); for (int i = 0; i < 250; i++) sb.append('x');
        c = Capture.from(null, sb.toString());
        eq("a long first line without a space is cut at 80 characters and gets an ellipsis", sb.substring(0, 80) + "\u2026", c.title);
        eq("the note keeps the whole long first line", sb.toString(), c.note);
        String para = "Write the grant report for the foundation, with the budget table and the two letters of support, before Friday";
        c = Capture.from(null, para + "\nsecond line");
        eq("a long first line is cut at its last space before 80 characters", "Write the grant report for the foundation, with the budget table and the two\u2026", c.title);
        eq("the note starts with the whole first line, then the rest", para + "\nsecond line", c.note);
        String sp = "a " + sb.substring(0, 100);
        c = Capture.from(null, sp);
        eq("a space only in the first half of the line is not used for the cut", sp.substring(0, 80) + "\u2026", c.title);
        StringBuilder exact = new StringBuilder(); for (int i = 0; i < 80; i++) exact.append('y');
        c = Capture.from(null, exact.toString());
        eq("a first line of exactly 80 characters is the title as it is", exact.toString(), c.title);
        eq("and leaves the note empty", "", c.note);
        StringBuilder em = new StringBuilder(); for (int i = 0; i < 79; i++) em.append('a'); em.append("\uD83D\uDE00z");
        c = Capture.from(null, em.toString());
        eq("a cut never splits an emoji", em.substring(0, 79) + "\u2026", c.title);
        eq("a card is sent as its title and its note", "Call Ewa\n\nAbout the cake\nand the date", Capture.shared("Call Ewa", "About the cake\r\nand the date\n"));
        eq("a card without a note is sent as its title", "Call Ewa", Capture.shared("Call Ewa", null));
        Capture lg = Capture.from(null, sp);
        ok("a title that is the beginning of the note is not sent twice", lg.title.endsWith("\u2026") && Capture.shared(lg.title, lg.note).equals(lg.note));
        eq("nothing shared makes no card", null, Capture.from(null, null));
        eq("only blanks make no card", null, Capture.from("  ", "\n \r\n"));
    }

    static void free() {
        Free.State s = Free.state(L(at(14, 0), at(15, 0)), NOW, END);
        eq("before an event the person is free until it starts", Free.FREE, s.kind);
        eq("free until the start of the event", at(14, 0), s.until);
        eq("free minutes are counted from now", 233, s.minutes);
        s = Free.state(L(at(9, 0), at(10, 30)), NOW, END);
        eq("an event that started earlier and still runs makes the person busy", Free.BUSY, s.kind);
        eq("busy until the end of the running event", at(10, 30), s.until);
        s = Free.state(L(at(8, 0), at(9, 0)), NOW, END);
        eq("an event that is over does not matter", Free.REST, s.kind);
        eq("free for the rest of the day ends at the day end", END, s.until);
        s = Free.state(L(at(10, 0), at(11, 0), at(10, 45), at(12, 0), at(11, 30), at(11, 40)), NOW, END);
        eq("overlapping and nested events merge into one busy stretch", at(12, 0), s.until);
        s = Free.state(L(at(10, 0), at(11, 0), at(11, 0), at(11, 30)), NOW, END);
        eq("events that touch merge too", at(11, 30), s.until);
        eq("a list in any order gives the same answer", at(11, 30), Free.state(L(at(11, 0), at(11, 30), at(10, 0), at(11, 0)), NOW, END).until);
        eq("an event after the day end does not shorten the free time", Free.REST, Free.state(L(END + H, END + 2 * H), NOW, END).kind);
        eq("no calendar data is no state", Free.NONE, Free.state(null, NOW, END).kind);
        eq("an empty calendar is free for the rest of the day", Free.REST, Free.state(L(), NOW, END).kind);
        eq("an empty or reversed event is ignored", Free.REST, Free.state(L(at(12, 0), at(12, 0), at(13, 0), at(12, 0)), NOW, END).kind);
        eq("an event that starts right now makes the person busy", Free.BUSY, Free.state(L(NOW, NOW + H), NOW, END).kind);
        eq("an event that ends right now no longer counts", Free.REST, Free.state(L(NOW - H, NOW), NOW, END).kind);

        eq("with 60 free minutes the suggestion is 50", 50, Free.suggestMinutes(60));
        eq("with 55 free minutes the suggestion is 50", 50, Free.suggestMinutes(55));
        eq("with 54 free minutes the suggestion is 20", 20, Free.suggestMinutes(54));
        eq("with 30 free minutes the suggestion is 20", 20, Free.suggestMinutes(30));
        eq("with 24 free minutes the suggestion is 10", 10, Free.suggestMinutes(24));
        eq("with 8 free minutes the suggestion is still 10", 10, Free.suggestMinutes(8));
        eq("with no free time the suggestion is 10", 10, Free.suggestMinutes(0));
        eq("with the whole day free the suggestion is 50", 50, Free.suggestMinutes(Integer.MAX_VALUE));

        eq("the start is the next quarter hour", at(10, 15), Free.suggestStart(null, NOW, END, TOM9));
        eq("on a quarter hour exactly the next one is taken", at(10, 30), Free.suggestStart(null, at(10, 15), END, TOM9));
        eq("a gap of 25 minutes or more is taken as it is", at(10, 15), Free.suggestStart(L(at(10, 40), at(11, 0)), NOW, END, TOM9));
        eq("a gap shorter than 25 minutes is passed over", at(11, 0), Free.suggestStart(L(at(10, 30), at(11, 0)), NOW, END, TOM9));
        eq("a running event moves the start to its end, rounded up", at(11, 15), Free.suggestStart(L(at(9, 0), at(11, 4)), NOW, END, TOM9));
        eq("back to back events are passed over together", at(12, 0), Free.suggestStart(L(at(10, 0), at(11, 0), at(11, 0), at(12, 0)), NOW, END, TOM9));
        eq("a busy rest of the day gives tomorrow morning", TOM9, Free.suggestStart(L(at(10, 0), at(23, 59)), NOW, END, TOM9));
        eq("late in the evening gives tomorrow morning", TOM9, Free.suggestStart(null, at(23, 50), END, TOM9));
        eq("a slot that just fits before midnight is today", at(23, 30), Free.suggestStart(null, at(23, 20), END, TOM9));
        eq("a slot that does not fit before midnight is tomorrow", TOM9, Free.suggestStart(null, at(23, 35), END, TOM9));
        eq("the day helpers fit: the day end of the fixed day is midnight", END, Calm.dayEnd(NOW, UTC));
    }
}
