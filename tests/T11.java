package pl.littlekanban;

import java.time.LocalDate;

/** The deadline (PLAN.md 17): read from words, its labels, in the backup and in the Markdown export. */
class T11 {
    static void eq(String name, Object want, Object got) { T.eq(name, want, got); }
    static final LocalDate THU = LocalDate.of(2026, 12, 24); // a Thursday

    static void run() {
        said("Pay the gas bill by Friday", "2026-12-25");
        said("pay the gas bill by friday and call Anna", "2026-12-25");
        said("Send the report by Thursday", "2026-12-24");
        said("Send the report by Wednesday", "2026-12-30");
        said("Call the bank by tomorrow", "2026-12-25");
        said("Finish it by tonight", "2026-12-24");
        said("The report is due on Monday", "2026-12-28");
        said("Tax form due 5 January", "2027-01-05");
        said("Tax form by the 5th of January", "2027-01-05");
        said("Tax form by January 5th", "2027-01-05");
        said("Order the cake by 31 December", "2026-12-31");
        said("Renew it by 29 February", "2028-02-29");
        said("Read Friday's paper", null);
        said("Wait until Friday", null);
        said("Go by train tomorrow", null);
        said("Stand by me", null);
        said("Pay by 31 February", null);
        said("Drop by Mondays", null);
        said("", null);
        eq("no text has no deadline", null, Due.fromWords(null, THU));
        eq("a deadline today says so", "due today", Due.label("2026-12-24", THU));
        eq("a deadline tomorrow says so", "due tomorrow", Due.label("2026-12-25", THU));
        eq("a later deadline names its day", "by Sat 26 Dec", Due.label("2026-12-26", THU));
        eq("a deadline in another year has the year", "by Tue 5 Jan 2027", Due.label("2027-01-05", THU));
        eq("a deadline that has passed says it was due", "was due Tue 22 Dec", Due.label("2026-12-22", THU));
        eq("days are counted across the clock change", 5, Due.days("2026-03-31", LocalDate.of(2026, 3, 26)));
        eq("a day is stored as it is", "2026-12-26", Due.valid("2026-12-26"));
        eq("an impossible day is refused", null, Due.valid("2026-02-31"));
        eq("an empty day is no deadline", null, Due.valid(""));
        try { backup(); } catch (Exception e) { eq("the deadline backup checks ran", "", "" + e); }
        Stats.Card c = new Stats.Card(1, null, null, 0, false, 1, 0, "Pay the gas bill", "", null);
        eq("a card starts with no deadline", null, c.due);
    }

    static void said(String text, String want) { eq("“" + text + "” said on Thursday 24 Dec 2026: " + (want == null ? "no deadline" : want), want, Due.fromWords(text, THU)); }

    static void backup() throws Exception {
        Backup.Snap s = T5.sample();
        eq("a backup made before deadlines is still accepted", null, Backup.check(s, 6));
        Backup.Table old = s.tables.get("cards");
        java.util.List<String> cols = new java.util.ArrayList<>(old.cols); cols.add("due");
        Backup.Table t = new Backup.Table(cols);
        for (java.util.List<Object> r : old.rows) { java.util.List<Object> n = new java.util.ArrayList<>(r); n.add(t.rows.isEmpty() ? "2026-12-26" : null); t.rows.add(n); }
        s.tables.put("cards", t);
        s.schema = 6;
        eq("a backup with a deadline is sound for schema 6", null, Backup.check(s, 6));
        eq("the deadline comes back from the backup", t, Backup.read(Backup.write(s)).tables.get("cards"));
    }
}
