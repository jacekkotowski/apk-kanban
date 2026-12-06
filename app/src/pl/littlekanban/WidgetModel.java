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

    /** The open session (running or paused). activeS is the live time so far, sessions how many sessions the card has (this one included). */
    static final class Open {
        final long sessionId, cardId, plannedS, activeS; final String title; final boolean countdown, running; final int sessions;
        Open(long sessionId, long cardId, String title, boolean countdown, long plannedS, long activeS, boolean running, int sessions) {
            this.sessionId = sessionId; this.cardId = cardId; this.title = title; this.countdown = countdown; this.plannedS = plannedS;
            this.activeS = activeS; this.running = running; this.sessions = sessions;
        }
    }

    /** The answer. id is the card (START) or the session (STOP, RESUME) the button was drawn for. base is on the elapsedRealtime clock. */
    static final class View {
        String state = EMPTY, title = "", sub = "", button = "", action = NONE, openDesc = "", buttonDesc = "";
        long id; boolean clock, countdown, running; long base;
    }

    /** "Start 20 min", or "Start stopwatch" for 0 minutes. */
    static String startLabel(int minutes) { return minutes > 0 ? "Start " + minutes + " min" : "Start stopwatch"; }

    /**
     * The length Start uses, as the app's Start does (index.html startSpec): the length used last ("10", "20", "50", "sw"; anything else is 20),
     * and with calendar free time known and shorter than that the suggested length instead. 0 = stopwatch.
     */
    static int minutes(String focusLast, String freeKind, int freeMin, int suggest) {
        if ("sw".equals(focusLast)) return 0;
        int m = "10".equals(focusLast) ? 10 : "50".equals(focusLast) ? 50 : 20;
        if (Free.FREE.equals(freeKind) && freeMin < m) return suggest;
        return m;
    }

    private static String clean(String s) { return s == null ? "" : s.replace('\n', ' ').trim(); }

    /** The title with its number: "#1 · Write", and just "#1" for a card with no title. */
    private static String numbered(String title) { return title.isEmpty() ? "#1" : "#1 · " + title; }

    static View build(List<Card> doing, Open open, int startMinutes, long nowElapsed) {
        View v = new View();
        if (open != null) { // a focus that runs wins over #1: the widget can never start a second one
            String t = clean(open.title);
            v.state = open.running ? RUNNING : PAUSED;
            v.title = t.isEmpty() ? "Focus" : t;
            v.sub = (open.running ? "" : "Paused · ") + "Session " + Math.max(1, open.sessions) + " on this card";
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
        v.title = numbered(t); v.id = c.id;
        v.openDesc = "Open Little Kanban: " + (t.isEmpty() ? "#1" : "#1, " + t);
        String name = t.isEmpty() ? "the first card" : t;
        if (!step.isEmpty()) { // a parent with an open step: the app's own Start moves the step into Doing, so the button opens the app
            v.state = PARENT; v.sub = "Next step: " + step; v.button = "Start"; v.action = OPEN;
            v.buttonDesc = "Open Little Kanban at Doing to start the next step: " + step;
            return v;
        }
        v.state = READY; v.sub = next.isEmpty() ? "" : "Next: " + next;
        v.button = startLabel(startMinutes); v.action = START;
        v.buttonDesc = (startMinutes > 0 ? "Start focus " + startMinutes + " min on " : "Start stopwatch on ") + name;
        return v;
    }
}
