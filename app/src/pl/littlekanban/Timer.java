package pl.littlekanban;

/**
 * The rules of the focus timer (PLAN.md section 5). Pure functions of plain values: no clock calls inside, no Android
 * imports, so tests/run.sh can fake every clock. Db stores the session and the alarm receiver calls it; neither
 * decides anything itself. Rule that decides every doubt: time is never invented. When the length of a running
 * stretch cannot be known, it counts as 0 and the session becomes "uncertain" for the user to settle.
 */
final class Timer {
    private Timer() {}

    /** A stopwatch nobody looked at for longer than this is "uncertain". */
    static final long UNSEEN_MS = 3L * 3600 * 1000;
    /** While a session runs and the app is open, last_seen_wall is refreshed at most this often. */
    static final long TOUCH_MS = 30_000;
    static final int RECOVER = 0, PAUSE = 1, STOP = 2;

    /** A session as stored. runWall, runElapsed and boot describe the running stretch and mean nothing unless status is "active". */
    static final class S {
        final boolean countdown;
        final long plannedS, activeS, runWall, runElapsed, boot, lastSeen;
        final String status;
        S(boolean countdown, long plannedS, long activeS, String status, long runWall, long runElapsed, long boot, long lastSeen) {
            this.countdown = countdown; this.plannedS = plannedS; this.activeS = activeS; this.status = status;
            this.runWall = runWall; this.runElapsed = runElapsed; this.boot = boot; this.lastSeen = lastSeen;
        }
    }

    /** What to write after a rule ran. changed = false means: write nothing. ivSecs > 0 means: add one work interval [ivStart, ivStart + ivSecs s). endWall > 0 sets the session's end. */
    static final class Outcome {
        boolean changed;
        String status;
        long activeS, runWall, runElapsed, boot, lastSeen, endWall, ivStart, ivSecs;
        Outcome(S s) {
            status = s.status; activeS = s.activeS; runWall = s.runWall; runElapsed = s.runElapsed; boot = s.boot; lastSeen = s.lastSeen;
        }
    }

    /** The session as it is after an outcome was written (tests use it to run rules one after another). */
    static S apply(S s, Outcome o) {
        return new S(s.countdown, s.plannedS, o.activeS, o.status, o.runWall, o.runElapsed, o.boot, o.lastSeen);
    }

    /**
     * Length in ms of the stretch that began at (runWall, runElapsed, boot). Same boot: the monotonic clock, immune to
     * wall-clock and time-zone changes. After a reboot the monotonic clock restarted, so the wall clock is the only
     * witness; if it is earlier than the start the length is unknown and -1 is returned.
     */
    static long stretchMs(long runWall, long runElapsed, long boot, long wallNow, long elapsedNow, long bootNow) {
        if (sameBoot(runWall, runElapsed, boot, wallNow, elapsedNow, bootNow)) return elapsedNow - runElapsed;
        if (wallNow >= runWall) return wallNow - runWall;
        return -1;
    }

    /** How far apart (ms) the boot moment may look, read from the wall clock, before an unknown boot count is taken for a reboot. */
    static final long BOOT_SLACK_MS = 120_000;

    /**
     * Whether the stretch began in this boot. The boot count decides when the phone reports one (above 0). Some phones
     * report 0 always; then the boot moment seen by the wall clock (wall minus elapsed) is compared: a reboot moves it by
     * the whole time since the old boot. Without this, a phone up longer after a reboot than before it would be measured
     * on the restarted monotonic clock and the stretch would come out wrong.
     */
    static boolean sameBoot(long runWall, long runElapsed, long boot, long wallNow, long elapsedNow, long bootNow) {
        if (bootNow != boot || elapsedNow < runElapsed) return false;
        if (boot > 0) return true;
        return Math.abs((wallNow - elapsedNow) - (runWall - runElapsed)) <= BOOT_SLACK_MS;
    }

    /**
     * Applies "the clocks now" to a session, closing its running stretch when the rules say so. RECOVER only settles what
     * must be settled (a countdown past its target, an unknown or unwatched stretch) and otherwise just refreshes lastSeen;
     * PAUSE and STOP also close the stretch. pausedEndWall is where a paused session's work ended (used by STOP on a paused
     * session). Calling it again on its own result changes nothing, so a duplicate stop or recovery is harmless.
     */
    static Outcome settle(S s, long wallNow, long elapsedNow, long bootNow, int action, long pausedEndWall) {
        Outcome o = new Outcome(s);
        if ("paused".equals(s.status)) {
            if (action == STOP) { o.changed = true; o.status = "stopped"; o.endWall = pausedEndWall; o.lastSeen = wallNow; }
            return o;
        }
        if (!"active".equals(s.status)) return o; // done, stopped, uncertain: nothing to change
        long ms = stretchMs(s.runWall, s.runElapsed, s.boot, wallNow, elapsedNow, bootNow);
        boolean unknown = ms < 0;
        long capMs = s.countdown ? Math.max(0, s.plannedS - s.activeS) * 1000 : Long.MAX_VALUE;
        boolean reached = s.countdown && !unknown && ms >= capMs;
        if (reached) ms = capMs; // unattended time after the target is never logged
        boolean unseen = !s.countdown && !unknown && s.lastSeen > 0 && wallNow - s.lastSeen > UNSEEN_MS;
        if (!unknown && !reached && !unseen && action == RECOVER) {
            if (wallNow - s.lastSeen >= TOUCH_MS || wallNow < s.lastSeen) { o.changed = true; o.lastSeen = wallNow; }
            return o;
        }
        long secs = unknown ? 0 : ms / 1000;
        o.changed = true; o.lastSeen = wallNow;
        o.runWall = 0; o.runElapsed = 0; o.boot = 0;
        o.activeS = s.activeS + secs;
        o.ivStart = s.runWall; o.ivSecs = secs;
        if (unknown) { o.status = "uncertain"; o.endWall = s.runWall; }
        else if (reached) { o.status = "done"; o.endWall = s.runWall + capMs; }
        else if (unseen) { o.status = "uncertain"; o.endWall = s.runWall + secs * 1000; }
        else if (action == PAUSE) { o.status = "paused"; }
        else { o.status = "stopped"; o.endWall = s.runWall + secs * 1000; }
        return o;
    }

    /** A paused session starts a new running stretch at these clocks. Anything else is left alone. */
    static Outcome resume(S s, long wallNow, long elapsedNow, long bootNow) {
        Outcome o = new Outcome(s);
        if (!"paused".equals(s.status)) return o;
        o.changed = true; o.status = "active"; o.runWall = wallNow; o.runElapsed = elapsedNow; o.boot = bootNow; o.lastSeen = wallNow;
        return o;
    }

    /** Seconds of work logged so far for the display, without writing anything; a countdown never shows more than its target. */
    static long liveSecs(S s, long wallNow, long elapsedNow, long bootNow) {
        if (!"active".equals(s.status)) return s.activeS;
        long ms = stretchMs(s.runWall, s.runElapsed, s.boot, wallNow, elapsedNow, bootNow);
        long total = s.activeS + (ms < 0 ? 0 : ms / 1000);
        return s.countdown ? Math.min(total, s.plannedS) : total;
    }

    /** When the alarm should ring, on the elapsedRealtime clock; -1 when none is needed or the clock of this boot no longer applies. */
    static long alarmElapsed(S s, long bootNow) {
        if (!"active".equals(s.status) || !s.countdown || s.boot != bootNow) return -1;
        return s.runElapsed + Math.max(0, s.plannedS - s.activeS) * 1000;
    }

    /** Milliseconds of [startWall, endWall) that fall inside the period [from, to); 0 when they do not meet. */
    static long clipMs(long startWall, long endWall, long from, long to) {
        long a = Math.max(startWall, from), b = Math.min(endWall, to);
        return b > a ? b - a : 0;
    }
}
