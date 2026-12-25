package pl.littlekanban;

import java.util.ArrayList;
import java.util.List;

/** Phase G checks (v0.4): what the home-screen widget shows for each state (WidgetModel). Answers are written by hand. */
final class T9 {
    private T9() {}

    static final long NOW = 5_000_000L; // elapsedRealtime of the moment
    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }
    static void ok(String n, boolean c) { T.eq(n, true, c); }

    static void run() { rows(); clocks(); edges(); lengths(); fits(); high(); }

    static List<WidgetModel.Card> doing(WidgetModel.Card... c) { List<WidgetModel.Card> l = new ArrayList<>(); for (WidgetModel.Card k : c) l.add(k); return l; }
    static WidgetModel.Card card(long id, String title, String next, String step) { return new WidgetModel.Card(id, title, next, step); }
    static WidgetModel.Open open(boolean countdown, long plannedS, long activeS, boolean running) {
        return new WidgetModel.Open(77, 5, "Write report", countdown, plannedS, activeS, running);
    }

    static void rows() {
        WidgetModel.View v = WidgetModel.build(doing(), null, 20, NOW);
        eq("empty Doing is the state empty", WidgetModel.EMPTY, v.state);
        eq("empty Doing asks to pick one thing", "Pick one thing to do", v.title);
        eq("empty Doing has no button", WidgetModel.NONE, v.action);
        eq("empty Doing has no clock", false, v.clock);
        eq("empty Doing opens the app from anywhere with a name", "Open Little Kanban: pick one thing to do", v.openDesc);
        eq("a missing list counts as empty Doing", WidgetModel.EMPTY, WidgetModel.build(null, null, 20, NOW).state);

        v = WidgetModel.build(doing(card(3, "Write report", null, null), card(4, "Other", null, null)), null, 20, NOW);
        eq("a card in Doing is the state ready", WidgetModel.READY, v.state);
        eq("the ready title is the card's own title, with no number before it", "Write report", v.title);
        eq("a card with no first step has no second line", "", v.sub);
        eq("20 minutes is just Start, so the title has more room", "Start", v.button);
        eq("the ready button starts the focus", WidgetModel.START, v.action);
        eq("the ready button carries the card it was drawn for", 3L, v.id);
        eq("ready has no clock", false, v.clock);
        eq("the title area is named for the screen reader", "Open Little Kanban: #1, Write report", v.openDesc);
        eq("the ready button is named for the screen reader", "Start focus 20 min on Write report", v.buttonDesc);
        
        v = WidgetModel.build(doing(card(3, "Write report", "outline the intro", null)), null, 50, NOW);
        eq("a first step stands under the title as in the app", "→ outline the intro", v.sub);
        eq("a length that is not 20 minutes is named on the button", "Start 50 min", v.button);

        v = WidgetModel.build(doing(card(3, "Write report", null, null)), null, 0, NOW);
        eq("the stopwatch length says Start stopwatch", "Start stopwatch", v.button);
        eq("the stopwatch button is named for the screen reader", "Start stopwatch on Write report", v.buttonDesc);

        v = WidgetModel.build(doing(card(3, "Plan trip", "ignored", "Book train")), null, 20, NOW);
        eq("a parent with an open step is the state parent", WidgetModel.PARENT, v.state);
        eq("a parent shows its title", "Plan trip", v.title);
        eq("a parent shows its next step", "→ Book train", v.sub);
        eq("a parent's button says Start", "Start", v.button);
        eq("a parent's Start opens the app at Doing", WidgetModel.OPEN, v.action);
        eq("a parent's Start is named for the screen reader", "Open Little Kanban at Doing to start the next step: Book train", v.buttonDesc);

        v = WidgetModel.build(doing(card(3, "Write report", null, null)), open(true, 1200, 300, true), 20, NOW);
        eq("a running focus is the state running", WidgetModel.RUNNING, v.state);
        eq("a running focus shows the title without a number", "Write report", v.title);
        eq("a running focus shows only its title and the clock", "", v.sub);
        eq("a running focus has a Stop button", "Stop", v.button);
        eq("Stop is the action of a running focus", WidgetModel.STOP, v.action);
        eq("Stop carries the session it was drawn for", 77L, v.id);
        eq("a running focus has a clock", true, v.clock);
        eq("a running focus ticks", true, v.running);
        eq("Stop is named for the screen reader", "Stop focus on Write report", v.buttonDesc);
        eq("a running title area says the focus runs", "Open Little Kanban: Write report, focus running", v.openDesc);

        v = WidgetModel.build(doing(card(3, "Write report", null, null)), open(true, 1200, 300, false), 20, NOW);
        eq("a paused focus is the state paused", WidgetModel.PAUSED, v.state);
        eq("a paused focus says Paused", "Paused", v.sub);
        eq("a paused focus has a Resume button", "Resume", v.button);
        eq("Resume is the action of a paused focus", WidgetModel.RESUME, v.action);
        eq("Resume carries the session it was drawn for", 77L, v.id);
        eq("a paused focus has a still clock", false, v.running);
        eq("a paused focus still shows a clock", true, v.clock);
        eq("Resume is named for the screen reader", "Resume focus on Write report", v.buttonDesc);
    }

    static void clocks() {
        WidgetModel.View v = WidgetModel.build(doing(), open(true, 1200, 300, true), 20, NOW);
        eq("a countdown is drawn as a countdown", true, v.countdown);
        eq("the countdown base is now plus the time left", NOW + 900_000L, v.base);
        v = WidgetModel.build(doing(), open(false, 0, 754, true), 20, NOW);
        eq("a stopwatch is not a countdown", false, v.countdown);
        eq("the stopwatch base is now minus the time so far", NOW - 754_000L, v.base);
        v = WidgetModel.build(doing(), open(true, 1200, 300, false), 20, NOW);
        eq("a paused countdown keeps the time left in its base", NOW + 900_000L, v.base);
        v = WidgetModel.build(doing(), open(false, 0, 90, false), 20, NOW);
        eq("a paused stopwatch keeps the time so far in its base", NOW - 90_000L, v.base);
        v = WidgetModel.build(doing(), open(true, 1200, 1500, true), 20, NOW);
        eq("a countdown past its target never shows time below zero", NOW, v.base);
    }

    static void edges() {
        WidgetModel.View v = WidgetModel.build(doing(card(3, "Write report", null, null)), open(false, 0, 10, true), 20, NOW);
        eq("a running focus on another card wins over number one", "Write report", v.title);
        eq("a running focus on another card has no Start", WidgetModel.STOP, v.action);
        v = WidgetModel.build(doing(card(9, "Other card", null, null)), open(false, 0, 10, true), 20, NOW);
        eq("a running focus wins over a different number one", WidgetModel.RUNNING, v.state);
        eq("the running title is the card with the focus, not number one", "Write report", v.title);
        v = WidgetModel.build(doing(card(3, "", null, null)), null, 20, NOW);
        eq("a card with no title is called by its number", "#1", v.title);
        eq("an empty title is named in the button description", "Start focus 20 min on the first card", v.buttonDesc);
        eq("an empty title has a plain open description", "Open Little Kanban: #1", v.openDesc);
        v = WidgetModel.build(doing(card(3, "   ", null, null)), null, 20, NOW);
        eq("a title of spaces counts as empty", "#1", v.title);
        v = WidgetModel.build(doing(card(3, "  Write\nreport ", "  ", null)), null, 20, NOW);
        eq("a title on two lines becomes one trimmed line", "Write report", v.title);
        eq("a first step of spaces shows nothing", "", v.sub);
        v = WidgetModel.build(doing(card(3, "Plan trip", null, "  ")), null, 20, NOW);
        eq("a parent whose step text is empty is an ordinary card", WidgetModel.READY, v.state);
        v = WidgetModel.build(doing(), new WidgetModel.Open(8, 5, "", false, 0, 0, true), 20, NOW);
        eq("a running focus whose card has no title is still named", "Focus", v.title);
    }

    static void lengths() {
        eq("Start is 20 minutes", 20, WidgetModel.minutes(Free.NONE, 0, 10));
        eq("free time shorter than 20 minutes gives the suggested length", 10, WidgetModel.minutes(Free.FREE, 15, 10));
        eq("free time of 20 minutes keeps it", 20, WidgetModel.minutes(Free.FREE, 20, 10));
        eq("busy time does not shorten the length", 20, WidgetModel.minutes(Free.BUSY, 0, 10));
        eq("the rest of the day does not shorten the length", 20, WidgetModel.minutes(Free.REST, 0, 10));
    }

    /** The high form of the widget: when, and what its button says. */
    static void high() {
        ok("a cell of 100 dp keeps the low form", !WidgetModel.high(100, 1.18f));
        ok("two cells (from 120 dp) give the buttons a row of their own", WidgetModel.high(120, 1.18f));
        ok("with a font 1.3 times as large it needs more height", !WidgetModel.high(120, 1.18f * 1.3f) && WidgetModel.high(134, 1.18f * 1.3f));
        ok("a launcher that names no size gets the low form", !WidgetModel.high(0, 1.18f));
        WidgetModel.View ready = WidgetModel.build(doing(card(3, "Write report", null, null)), null, 20, NOW), run = WidgetModel.build(doing(), open(true, 1200, 300, true), 20, NOW);
        eq("the high form says how long Start is, shorter where there is less room", "[Start 20 min, ▶ 20 min, Start]", java.util.Arrays.toString(WidgetModel.labels(ready, 20)));
        eq("another length is named as before", "[Start 10 min]", java.util.Arrays.toString(WidgetModel.labels(WidgetModel.build(doing(card(3, "Write report", null, null)), null, 10, NOW), 10)));
        eq("a parent's Start opens the app, so it promises no minutes", "[Start]", java.util.Arrays.toString(WidgetModel.labels(WidgetModel.build(doing(card(4, "Trip", null, "Book train")), null, 20, NOW), 20)));
        eq("a running focus keeps Stop", "[Stop]", java.util.Arrays.toString(WidgetModel.labels(run, 20)));
        for (float font : new float[]{0.85f, 1f, 1.3f, 2f}) for (int h = 60; h < 300; h++) if (WidgetModel.high(h, 1.18f * font)) {
            WidgetModel.Fit f = WidgetModel.fit(run, h - WidgetModel.ROW, 1.18f * font, 50);
            ok("the smallest high form (font " + font + ") still shows the title and a clock of 20 sp or more", f.lines >= 1 && f.clockSp >= 20);
            break;
        }
    }

    /** Roboto: a line is 1.18 of its text size. wide: the largest clock the width allows, in sp. */
    static String fit(WidgetModel.View v, int height, float font, float wide) {
        WidgetModel.Fit f = WidgetModel.fit(v, height, 1.18f * font, wide);
        return (f.lines == 0 ? "no title" : f.lines == 1 ? "1 line" : f.lines + " lines") + (f.sub ? ", second line" : "") + (v.clock ? ", clock " + f.clockSp : "");
    }

    /** What fits on low and high widgets, at the usual and at a large phone font (heights in dp; one cell is about 70 to 110). Worked out by hand. */
    static void fits() {
        WidgetModel.View title = WidgetModel.build(doing(card(3, "Write report", null, null)), null, 20, NOW);
        WidgetModel.View step = WidgetModel.build(doing(card(3, "Write report", "outline the intro", null)), null, 20, NOW);
        WidgetModel.View run = WidgetModel.build(doing(), open(true, 1200, 300, true), 20, NOW), paused = WidgetModel.build(doing(), open(true, 1200, 300, false), 20, NOW);
        eq("a title alone may take two lines on a low widget", "2 lines", fit(title, 60, 1f, 50));
        eq("the title and its step fit on a cell of 76 dp", "2 lines, second line", fit(step, 76, 1f, 50));
        eq("on a lower cell the title gives up its second line, not the step", "1 line, second line", fit(step, 60, 1f, 50));
        eq("on a very low widget the step goes, the title stays", "1 line", fit(step, 52, 1f, 50));
        eq("the title stays however low the widget is", "1 line", fit(title, 30, 1.3f, 50));
        eq("a running focus has a large clock on a low cell", "1 line, clock 28", fit(run, 76, 1f, 50));
        eq("a running focus on a high cell shows a long title too", "2 lines, clock 28", fit(run, 100, 1f, 50));
        eq("on a very low widget the clock is smaller, not cut", "1 line, clock 24", fit(run, 60, 1f, 50));
        eq("a clock that has no room beside the title stands alone", "no title, clock 28", fit(run, 56, 1.3f, 50));
        eq("a narrow widget makes the clock smaller, so that it stays on one line", "2 lines, clock 23", fit(run, 100, 1f, 23.9f));
        eq("Paused and the clock are both seen on a cell of 76 dp", "1 line, second line, clock 22", fit(paused, 76, 1f, 50));
        eq("Paused goes before the clock is cut: the button still says Resume", "1 line, clock 28", fit(paused, 70, 1f, 50));
        eq("with a font 1.3 times as large the title keeps one line above the step on a low cell", "1 line, second line", fit(step, 76, 1.3f, 50));
        eq("with a font 1.3 times as large a high cell shows everything", "2 lines, second line", fit(step, 100, 1.3f, 50));
        int over = 0;
        for (int h = 56; h <= 200; h += 2) for (float font : new float[]{0.85f, 1f, 1.15f, 1.3f, 1.5f}) for (float wide : new float[]{17, 25, 50}) for (WidgetModel.View v : new WidgetModel.View[]{title, step, run, paused}) {
            WidgetModel.Fit f = WidgetModel.fit(v, h, 1.18f * font, wide);
            float used = 1.18f * font * (16 * (f.lines + (f.sub ? 1 : 0)) + f.clockSp);
            if (used > h - 16 + (v.clock ? 4.01f : 0.01f) || f.clockSp > wide || v.clock && f.clockSp < Math.min(17, wide)) over++;
        }
        eq("at no height, width and font size is more shown than fits", 0, over);
    }
}
