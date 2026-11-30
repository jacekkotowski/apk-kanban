package pl.littlekanban;

/**
 * The rules that connect a column's role to a card's started and done times, and the checks on column edits.
 * Behaviour reads the role, never the column's name. No Android imports, so tests/run.sh can test it on a PC.
 */
final class Flow {
    private Flow() {}

    static final String[] ROLES = {"backlog", "active", "blocked", "done", "custom"};

    static boolean validRole(String r) {
        for (String x : ROLES) if (x.equals(r)) return true;
        return false;
    }

    /** Work starts when a card first enters an active or blocked column; a blocked card is still work in progress. */
    static boolean startsWork(String role) { return "active".equals(role) || "blocked".equals(role); }

    /** The started time after a card enters a column with this role: kept when set, else now for active or blocked. */
    static Long started(Long current, String toRole, long now) {
        if (current != null) return current;
        return startsWork(toRole) ? Long.valueOf(now) : null;
    }

    /** The done time after a move: set on entering done, cleared on leaving done, otherwise unchanged. */
    static Long done(Long current, String fromRole, String toRole, long now) {
        boolean toDone = "done".equals(toRole), fromDone = "done".equals(fromRole);
        if (toDone && !fromDone) return now;
        if (fromDone && !toDone) return null;
        return current;
    }

    /** A column name or card title trimmed and cut to max characters; null when nothing is left. */
    static String clean(String s, int max) {
        if (s == null) return null;
        s = s.trim();
        if (s.isEmpty()) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** A work-in-progress limit from text: a positive whole number, or null (no limit) for empty, zero or junk. */
    static Integer wipLimit(String s) {
        if (s == null) return null;
        try {
            int n = Integer.parseInt(s.trim());
            return n > 0 && n < 1000 ? Integer.valueOf(n) : null;
        } catch (NumberFormatException e) { return null; }
    }
}
