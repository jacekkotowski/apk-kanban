package pl.littlekanban;

/**
 * Splits what another app shares (a subject and a text), or a long text pasted into an add field, into a card title and a note
 * (PLAN.md section 10.2 quick capture, 14.1 paste).
 * No Android imports, so tests/run.sh tests it on a PC.
 */
final class Capture {
    static final int MAX_TITLE = 80; // PLAN.md 14.1: a pasted or shared text longer than this gives a title of its beginning
    final String title, note;

    private Capture(String title, String note) { this.title = title; this.note = note; }

    /** The card to make, or null when there is nothing to make it from. */
    static Capture from(String subject, String text) {
        String s = lines(subject), t = lines(text);
        String src = firstLine(s).isEmpty() ? t : s, other = src == s ? t : s;
        String first = firstLine(src);
        if (first.isEmpty()) return null;
        StringBuilder note = new StringBuilder();
        String rest = src.substring(src.indexOf(first) + first.length()).trim();
        if (first.length() > MAX_TITLE) { // the title is the beginning, cut at a space; the note keeps the whole line, so it reads whole
            int cut = first.lastIndexOf(' ', MAX_TITLE);
            if (cut < MAX_TITLE / 2) { cut = MAX_TITLE; if (Character.isHighSurrogate(first.charAt(cut - 1))) cut--; }
            rest = (first + "\n" + rest).trim();
            first = first.substring(0, cut).trim() + "\u2026";
        }
        add(note, rest);
        if (!other.equals(src) && !other.equals(first)) add(note, other);
        return new Capture(first, note.toString());
    }

    /** A card as text for another app: the title, then its note. A title that is only the beginning of its own note ("Call the ...") is left out: the note says it whole. */
    static String shared(String title, String note) {
        String t = lines(title), n = lines(note);
        if (n.isEmpty()) return t;
        if (t.isEmpty() || t.endsWith("\u2026") && n.startsWith(t.substring(0, t.length() - 1)) || n.equals(t)) return n;
        return t + "\n\n" + n;
    }

    private static void add(StringBuilder b, String part) {
        if (part.isEmpty()) return;
        if (b.length() > 0) b.append('\n');
        b.append(part);
    }

    private static String lines(String s) { return s == null ? "" : s.replace("\r\n", "\n").replace('\r', '\n').trim(); }

    private static String firstLine(String s) {
        for (String l : s.split("\n")) if (!l.trim().isEmpty()) return l.trim();
        return "";
    }
}
