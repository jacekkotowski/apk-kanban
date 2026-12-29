package pl.littlekanban;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A task spoken into the orange widget (0.8.0-beta8): the first words heard are the title, the rest of the talk the note.
 * "first" is the first piece the recognizer gave (Whisper cuts it at the first pause); "all" is the whole text. No Android imports.
 */
final class SpokenTask {
    private SpokenTask() {}

    static final int MAX = 60;
    // spoken fillers and lead-ins before the task itself, Polish and English, dropped from the start (repeated: "eee, dobra, dodaj zadanie")
    private static final Pattern LEAD = Pattern.compile(
            "^(?:(?:e+|y+|m+|um+|uh+|hm+|no więc|więc|dobra|dobrze|okej|ok|okay|so|well|right|nowe zadanie|dodaj zadanie|zadanie|add a task|new task|task|note)(?=[\\s,.:;!?-]|$)[\\s,.:;!?-]*)+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** {title, note}; null title when nothing was said. */
    static String[] split(String first, String all) {
        String a = clean(all), f = clean(first);
        if (a.isEmpty()) return new String[]{null, ""};
        if (f.isEmpty() || !a.startsWith(f)) f = a; // the first piece is the beginning of the whole text; if not, the text alone decides
        String body = LEAD.matcher(a).replaceFirst("");
        if (body.isEmpty()) body = a;
        f = LEAD.matcher(f).replaceFirst("");
        if (f.isEmpty() || !body.startsWith(f)) f = body;
        String sentence = firstSentence(f);
        String rest = body.substring(sentence.length()).trim();
        String title = trimEnd(sentence);
        String note = rest;
        if (title.length() > MAX) { // the title is the beginning, cut at a space; the note starts with the whole sentence, so nothing is lost
            int cut = title.lastIndexOf(' ', MAX);
            if (cut < MAX / 2) cut = MAX;
            note = (sentence + " " + rest).trim();
            title = trimEnd(title.substring(0, cut)) + "\u2026";
        }
        return new String[]{cap(title), lines(cap(note))};
    }

    private static String clean(String s) { return s == null ? "" : s.replaceAll("\\s+", " ").trim(); }

    /** Up to and with the first . ? ! that ends a sentence (not 3.5 or "np."), else all of it. */
    private static String firstSentence(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c == '.' || c == '?' || c == '!') && (i + 1 == s.length() || s.charAt(i + 1) == ' ') && i >= 3) {
                String word = s.substring(s.lastIndexOf(' ', i) + 1, i).toLowerCase(Locale.ROOT);
                if (c == '.' && (word.equals("np") || word.equals("ul") || word.equals("godz") || word.equals("dr") || word.equals("mr") || word.equals("mrs"))) continue;
                return s.substring(0, i + 1);
            }
        }
        return s;
    }

    private static String trimEnd(String s) { return s.replaceAll("[\\s,.;:!-]+$", "").trim(); }

    private static String cap(String s) { return s.isEmpty() ? s : s.substring(0, s.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT) + s.substring(s.offsetByCodePoints(0, 1)); }

    /** One sentence per line, so the note reads as a list of points. */
    private static String lines(String s) { return s.replaceAll("([.?!]) (?=\\p{Lu})", "$1\n"); }
}
