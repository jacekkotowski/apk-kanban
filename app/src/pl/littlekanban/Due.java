package pl.littlekanban;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A card's deadline (PLAN.md 17): a calendar day, kept as "2026-12-26" with no time and no zone. It is read from the words of a to-do
 * only after "by" or "due" ("Pay the gas bill by Friday"), so a day that is merely mentioned never becomes a deadline.
 */
final class Due {
    private Due() {}

    private static final String[] DAYS = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"};
    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};
    private static final String[] D = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
    private static final String[] M = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final String MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december)";
    private static final String NTH = "(\\d{1,2})(?:st|nd|rd|th)?";
    private static final Pattern WORDS = Pattern.compile("\\b(?:by|due)\\s+(?:by\\s+|on\\s+)?(?:the\\s+)?(?:"
            + "(today|tonight|tomorrow)|(monday|tuesday|wednesday|thursday|friday|saturday|sunday)|" + NTH + "\\s+(?:of\\s+)?" + MONTH + "|" + MONTH + "\\s+" + NTH + ")\\b", Pattern.CASE_INSENSITIVE);

    /** The deadline said in the text, as an ISO day, or null. A weekday is the next one, today included; a date that has passed this year is next year's. */
    static String fromWords(String text, LocalDate today) {
        if (text == null) return null;
        Matcher m = WORDS.matcher(text);
        while (m.find()) {
            if (m.group(1) != null) return today.plusDays("tomorrow".equalsIgnoreCase(m.group(1)) ? 1 : 0).toString();
            if (m.group(2) != null) return today.plusDays((at(DAYS, m.group(2)) - (today.getDayOfWeek().getValue() - 1) + 7) % 7).toString();
            int day = Integer.parseInt(m.group(3) != null ? m.group(3) : m.group(6)), month = at(MONTHS, m.group(4) != null ? m.group(4) : m.group(5)) + 1;
            for (int y = today.getYear(); y < today.getYear() + 5; y++) { // 29 February waits for its year
                LocalDate d;
                try { d = LocalDate.of(y, month, day); } catch (Exception e) { continue; }
                if (!d.isBefore(today)) return d.toString();
            }
        }
        return null;
    }

    private static int at(String[] a, String s) { return java.util.Arrays.asList(a).indexOf(s.toLowerCase(Locale.ROOT)); }

    /** The day as it is stored, or null when the text is not a day. */
    static String valid(String iso) {
        try { return iso == null || iso.isEmpty() ? null : LocalDate.parse(iso).toString(); } catch (Exception e) { return null; }
    }

    /** Days from today to the deadline; negative when it has passed. */
    static int days(String iso, LocalDate today) { return (int) ChronoUnit.DAYS.between(today, LocalDate.parse(iso)); }

    /** "due today", "due tomorrow", "by Sat 26 Dec" (with the year when it is another one), "was due Tue 22 Dec". */
    static String label(String iso, LocalDate today) {
        LocalDate d = LocalDate.parse(iso);
        int n = days(iso, today);
        if (n == 0) return "due today";
        if (n == 1) return "due tomorrow";
        return (n < 0 ? "was due " : "by ") + D[d.getDayOfWeek().getValue() - 1] + " " + d.getDayOfMonth() + " " + M[d.getMonthValue() - 1]
                + (d.getYear() == today.getYear() ? "" : " " + d.getYear());
    }
}
