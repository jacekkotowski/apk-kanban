package pl.littlekanban;

/**
 * Splits what another app shares (a subject and a text) into a card title and a note (PLAN.md section 10.2, quick capture).
 * No Android imports, so tests/run.sh tests it on a PC.
 */
final class Capture {
    static final int MAX_TITLE = 200;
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
        if (first.length() > MAX_TITLE) { // the cut part is not lost: it starts the note
            int cut = MAX_TITLE;
            if (Character.isHighSurrogate(first.charAt(cut - 1))) cut--;
            rest = (first.substring(cut).trim() + "\n" + rest).trim();
            first = first.substring(0, cut).trim();
        }
        add(note, rest);
        if (!other.equals(src) && !other.equals(first)) add(note, other);
        return new Capture(first, note.toString());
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
