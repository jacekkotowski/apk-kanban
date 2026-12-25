package pl.littlekanban;

import java.util.List;

/**
 * What the home-screen widget shows (PLAN.md section 12.1): one state, its texts, one button and the clock. Plain values in, plain values out,
 * no Android imports, so tests/run.sh tests every row of the table on a PC. NextWidget only paints what this decides.
 */
final class WidgetModel {
    private WidgetModel() {}

    static final String EMPTY = "empty", READY = "ready", PARENT = "parent", RUNNING = "running", PAUSED = "paused";
    /** What the button does: OPEN opens the app at Doing; START, STOP and RESUME go to WidgetAction (NONE: no button). */
    static final String NONE = "none", OPEN = "open", START = "start", STOP = "stop", RESUME = "resume";

    /** A card of Doing, in order. next: the card's own first step text (may be null or empty). step: the title of a parent's first open step, else null. */
    static final class Card {
        final long id; final String title, next, step;
        Card(long id, String title, String next, String step) { this.id = id; this.title = title; this.next = next; this.step = step; }
    }

    /** The open session (running or paused). activeS is the live time so far. */
    static final class Open {
        final long sessionId, cardId, plannedS, activeS; final String title; final boolean countdown, running;
        Open(long sessionId, long cardId, String title, boolean countdown, long plannedS, long activeS, boolean running) {
            this.sessionId = sessionId; this.cardId = cardId; this.title = title; this.countdown = countdown; this.plannedS = plannedS;
            this.activeS = activeS; this.running = running;
        }
    }

    /** The answer. id is the card (START) or the session (STOP, RESUME) the button was drawn for. base is on the elapsedRealtime clock. */
    static final class View {
        String state = EMPTY, title = "", sub = "", button = "", action = NONE, openDesc = "", buttonDesc = "";
        long id; boolean clock, countdown, running; long base;
    }

    static final int MINUTES = 20;

    /** "Start": it always means 20 minutes, and the title needs the room. Another length is named: "Start 10 min", "Start stopwatch" (0 minutes). */
    static String startLabel(int minutes) { return minutes == MINUTES ? "Start" : minutes > 0 ? "Start " + minutes + " min" : "Start stopwatch"; }

    /**
     * The length Start uses, as the app's Start does (index.html startSpec): always 20 (Jacek, 2026-12-24: "I find it 20 min best"),
     * and with calendar free time known and shorter than that the suggested length instead.
     */
    static int minutes(String freeKind, int freeMin, int suggest) {
        return Free.FREE.equals(freeKind) && freeMin < MINUTES ? suggest : MINUTES;
    }

    private static String clean(String s) { return s == null ? "" : s.replace('\n', ' ').trim(); }

    /** What fits on a widget: the lines of the title (0 to 2), whether the line under it is shown, the size of the clock in sp. */
    static final class Fit { int lines; boolean sub; int clockSp; }

    /** What the row of buttons of a high widget needs besides the texts: 48 dp and a gap of 8. */
    static final int ROW = 56;

    /**
     * True when the widget is high enough for the buttons to have a row of their own, with words on them (PLAN.md 19): two lines of 16 sp and a
     * bit must still fit above, so that nothing he could read on the low form is lost. The same for every state, so the form never jumps.
     */
    static boolean high(int heightDp, float sp) { return heightDp - ROW - 16 >= 2.5f * 16 * sp; }

    /** What the button of the high form may say, the best first; the first that fits is taken. It says how long: "Start 20 min". */
    static String[] labels(View v, int minutes) {
        return START.equals(v.action) && minutes == MINUTES ? new String[]{"Start " + MINUTES + " min", "▶ " + MINUTES + " min", v.button} : new String[]{v.button};
    }

    /**
     * What fits on a widget this high, so that no text is cut through the middle: a low cell or a large phone font shows fewer lines, never half of one.
     * sp: how high a line is, in dp for each sp of its text size; widest: the largest clock, in sp, that the width allows.
     * Title and second line are 16 sp, 16 dp are the space above and below. The clock takes what is left, up to 28 sp; it may go 4 dp over,
     * because under its digits is only empty space. Where the title would leave it less than 20 sp, the clock stands alone.
     */
    static Fit fit(View v, int heightDp, float sp, float widest) {
        Fit f = new Fit();
        float line = 16 * sp, room = heightDp - 16 + (v.clock ? 4 : 0);
        int most = v.clock ? (int) Math.min(28, widest) : 0, least = Math.min(20, most);
        f.sub = !v.sub.isEmpty() && 2 * line + least * sp <= room;
        int under = f.sub ? 1 : 0;
        f.lines = (under + 2) * line + most * sp <= room ? 2 : !v.clock || (under + 1) * line + least * sp <= room ? 1 : 0;
        f.clockSp = (int) Math.min(most, (room - (under + f.lines) * line) / sp);
        return f;
    }

    static View build(List<Card> doing, Open open, int startMinutes, long nowElapsed) {
        View v = new View();
        if (open != null) { // a focus that runs wins over #1: the widget can never start a second one
            String t = clean(open.title);
            v.state = open.running ? RUNNING : PAUSED;
            v.title = t.isEmpty() ? "Focus" : t;
            v.sub = open.running ? "" : "Paused";
            v.clock = true; v.countdown = open.countdown; v.running = open.running;
            long activeMs = Math.max(0, open.activeS) * 1000;
            v.base = open.countdown ? nowElapsed + Math.max(0, open.plannedS * 1000 - activeMs) : nowElapsed - activeMs;
            v.action = open.running ? STOP : RESUME; v.id = open.sessionId;
            v.button = open.running ? "Stop" : "Resume";
            v.openDesc = "Open Little Kanban: " + v.title + (open.running ? ", focus running" : ", focus paused");
            v.buttonDesc = (open.running ? "Stop focus on " : "Resume focus on ") + v.title;
            return v;
        }
        if (doing == null || doing.isEmpty()) {
            v.title = "Pick one thing to do"; v.openDesc = "Open Little Kanban: pick one thing to do";
            return v;
        }
        Card c = doing.get(0);
        String t = clean(c.title), step = clean(c.step), next = clean(c.next);
        v.title = t.isEmpty() ? "#1" : t; v.id = c.id;
        v.openDesc = "Open Little Kanban: " + (t.isEmpty() ? "#1" : "#1, " + t);
        String name = t.isEmpty() ? "the first card" : t;
        if (!step.isEmpty()) { // a parent with an open step: the app's own Start moves the step into Doing, so the button opens the app
            v.state = PARENT; v.sub = "→ " + step; v.button = "Start"; v.action = OPEN;
            v.buttonDesc = "Open Little Kanban at Doing to start the next step: " + step;
            return v;
        }
        v.state = READY; v.sub = next.isEmpty() ? "" : "→ " + next;
        v.button = startLabel(startMinutes); v.action = START;
        v.buttonDesc = (startMinutes > 0 ? "Start focus " + startMinutes + " min on " : "Start stopwatch on ") + name;
        return v;
    }
}
