package pl.littlekanban;

/** 0.8.0-beta8: a task spoken into the orange widget (SpokenTask) and its stop rule (VoiceNote.Stopper.task). Answers written by hand. */
final class T12 {
    private T12() {}
    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }

    static void run() {
        String a = "kupić mleko. Pamiętaj, że w Lidlu jest taniej. Weź też chleb";
        String[] r = SpokenTask.split("kupić mleko.", a);
        eq("task: first sentence is the title", "Kupić mleko", r[0]);
        eq("task: the rest is the note, a sentence a line", "Pamiętaj, że w Lidlu jest taniej.\nWeź też chleb", r[1]);
        r = SpokenTask.split("call the plumber about the kitchen sink", "call the plumber about the kitchen sink he said Tuesday works");
        eq("task: no punctuation, the first piece is the title", "Call the plumber about the kitchen sink", r[0]);
        eq("task: no punctuation, the rest is the note", "He said Tuesday works", r[1]);
        r = SpokenTask.split("eee, dobra, dodaj zadanie zadzwonić do Ani", "eee, dobra, dodaj zadanie zadzwonić do Ani w sprawie dachu");
        eq("task: fillers and lead-in dropped", "Zadzwonić do Ani", r[0]);
        eq("task: lead-in note", "W sprawie dachu", r[1]);
        String longS = "przygotować prezentację na zebranie zarządu o wynikach sprzedaży w czwartym kwartale.";
        r = SpokenTask.split(longS, longS + " Dodać wykresy");
        eq("task: a long first sentence is cut at a space", "Przygotować prezentację na zebranie zarządu o wynikach…", r[0]);
        eq("task: the note keeps the whole sentence", "Przygotować prezentację na zebranie zarządu o wynikach sprzedaży w czwartym kwartale.\nDodać wykresy", r[1]);
        r = SpokenTask.split("", "  ");
        eq("task: nothing said, no title", null, r[0]);
        r = SpokenTask.split("np. jutro", "np. jutro oddać książkę");
        eq("task: 'np.' does not end the sentence", "Np. jutro", r[0]);
        r = SpokenTask.split("buy stamps", "buy stamps");
        eq("task: only a title, empty note", "", r[1]);

        VoiceNote.Stopper s = new VoiceNote.Stopper(); s.task();
        String why = null; for (int t = 0; t < 2000 && why == null; t += 40) why = s.feed(true, 40);
        for (int t = 0; t < 3000 && why == null; t += 40) why = s.feed(false, 40);
        eq("task stop: 3 s of quiet goes on", null, why);
        for (int t = 0; t < 1040 && why == null; t += 40) why = s.feed(false, 40);
        eq("task stop: 4 s of quiet ends it", "quiet", why);
        s = new VoiceNote.Stopper(); s.task(); why = null; int ms = 0;
        while (why == null && ms < 400_000) { why = s.feed(true, 40); ms += 40; }
        eq("task stop: 5 minutes at most", "limit 300000", why + " " + ms);
    }
}
