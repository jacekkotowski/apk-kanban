package pl.littlekanban;

/** Voice notes (PLAN.md section 15): FlatRaster's voice chain at 16 kHz on synthetic sound (VoiceClip), the note's stream, stop rule and backup (VoiceNote). */
final class T10 {
    private T10() {}

    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }
    static void ok(String n, boolean c) { T.eq(n, true, c); }

    static void run() { wav(); chain(); skip(); stream(); stopper(); words(); addWords(); try { backup(); } catch (Exception e) { eq("the voice backup checks ran", "", "" + e); } }

    static void wav() {
        byte[] p = VoiceClip.pcm(new short[]{0, 256, 0}, 1, 2);
        eq("the pipe bytes of 256 are 00 01", "00 01", String.format("%02x %02x", p[0] & 255, p[1] & 255));
    }

    /** 1.5 s of faint noise, 2 s of a loud vowel-like sound (150 Hz with harmonics, 3 Hz wobble), 1.5 s of the noise again. */
    static short[] speechLike(double loud) {
        java.util.Random r = new java.util.Random(7);
        short[] s = new short[5 * VoiceClip.FS];
        for (int i = 0; i < s.length; i++) {
            double t = i / (double) VoiceClip.FS, v = 60 * r.nextGaussian();
            if (t >= 1.5 && t < 3.5) {
                double env = 0.6 + 0.4 * Math.sin(2 * Math.PI * 3 * t);
                for (int h = 1; h <= 12; h++) v += loud * env / h * Math.sin(2 * Math.PI * 150 * h * t + h);
            }
            s[i] = (short) Math.max(-32768, Math.min(32767, Math.round(v)));
        }
        return s;
    }

    static int peak(short[] s, double from, double to) {
        int p = 0; for (int i = (int) (from * VoiceClip.FS); i < (int) (to * VoiceClip.FS); i++) p = Math.max(p, Math.abs((int) s[i])); return p;
    }

    /** A long note leaves out long silences (Skip, PLAN.md 24): all of HOLD_MS after sound is kept, then nothing, then BEFORE_MS and the chunk. */
    static void skip() {
        Skip k = new Skip(40); short[] c = new short[VoiceClip.CHUNK]; int kept = 0;
        eq("a chunk with sound is coded at once", 1, k.feed(c, true).size());
        for (int i = 0; i < 250; i++) kept += k.feed(c, false).size();   // 10 s of quiet
        eq("of 10 s of quiet after sound, the first 5 s are coded", 125, kept);
        eq("half the 10 s is left out, minus the second kept aside", 4000L, k.skippedMs);
        c[0] = 99; java.util.List<short[]> back = k.feed(c, true);
        eq("when sound comes back, the second kept aside is coded first, then the chunk", 26, back.size());
        eq("the chunk is copied, so the microphone's buffer can be reused", 99, (int) back.get(25)[0]);
        Skip r = new Skip(40); java.util.Random g = new java.util.Random(3); short[] n = new short[VoiceClip.CHUNK]; boolean any = false;
        for (int i = 0; i < 300; i++) { for (int j = 0; j < n.length; j++) n[j] = (short) (200 * g.nextGaussian()); any |= r.raw(n); }
        ok("steady noise is never 6 dB above the room's quiet", !any);
        for (int j = 0; j < n.length; j++) n[j] = (short) (2000 * Math.sin(j * 0.2));
        ok("a 1.3 kHz sound 20 dB over the noise is", r.raw(n));
        for (int j = 0; j < n.length; j++) n[j] = (short) (3000 * Math.sin(2 * Math.PI * 50 * j / 16000.0) + 200 * g.nextGaussian());
        ok("a 50 Hz hum is not counted: the level is taken above 180 Hz", !r.raw(n));
    }

    static void chain() {
        short[] raw = speechLike(30000), out = VoiceClip.clean(raw);
        eq("the clean clip is as long as the recording", raw.length, out.length);
        ok("the chain never goes past its ceiling of 18000 on a loud voice (got " + peak(out, 0, 5) + ")", peak(out, 0, 5) <= 18000);
        short[] quiet = VoiceClip.clean(speechLike(1500));
        int voice = peak(quiet, 2.0, 3.5), after = peak(quiet, 4.3, 5.0);
        ok("a quiet voice is raised (peak " + voice + " from about 1500)", voice > 3000);
        ok("the pause after the voice is at least 12 dB under it (" + after + " against " + voice + ")", after * 4 <= voice);
        short[] again = VoiceClip.clean(speechLike(1500));
        eq("the chain gives the same sound twice", java.util.Arrays.toString(quiet).hashCode(), java.util.Arrays.toString(again).hashCode());
    }

    static void stream() {
        VoiceNote.Writer w = new VoiceNote.Writer(VoiceNote.Q);
        w.block(new byte[]{1, 2, 3}, 3); w.block(new byte[0], 0);
        byte[] s = w.bytes();
        eq("a note's stream starts with the .dred header of Codec2 Recorder", "DRED 1 12 4 50", "" + (char) s[0] + (char) s[1] + (char) s[2] + (char) s[3] + " " + s[4] + " " + s[5] + " " + s[6] + " " + s[7]);
        eq("two blocks of 3 and 0 bytes take 8 + 5 + 2 bytes", 15, s.length);
        java.util.List<byte[]> b = VoiceNote.blocks(VoiceNote.fromText(VoiceNote.toText(s)));
        eq("the blocks come back through base64", "[1, 2, 3] []", java.util.Arrays.toString(b.get(0)) + " " + java.util.Arrays.toString(b.get(1)));
        eq("a block cut short at the end is left out", 1, VoiceNote.blocks(java.util.Arrays.copyOf(s, 14)).size());
        boolean refused = false;
        try { VoiceNote.blocks("hello world".getBytes()); } catch (IllegalArgumentException e) { refused = true; }
        ok("text that is not a note is refused", refused);
    }

    static String run(VoiceNote.Stopper st, boolean voice, int ms) { String r = null; for (int t = 0; t < ms && r == null; t += 40) r = st.feed(voice, 40); return r; }

    static void stopper() {
        VoiceNote.Stopper a = new VoiceNote.Stopper();
        eq("silence at the start does not stop it before 8 s", null, run(a, false, 7960));
        eq("no speech in 8 s stops it", "nothing", a.feed(false, 40));
        VoiceNote.Stopper b = new VoiceNote.Stopper();
        run(b, false, 2000); run(b, true, 3000);
        eq("a pause of under 1.5 s after speech does not stop it", null, run(b, false, 1440));
        run(b, true, 400);
        eq("1.5 s of quiet after speech stops it", "quiet", run(b, false, 1600));
        VoiceNote.Stopper c = new VoiceNote.Stopper();
        eq("speaking without a pause stops at one minute", "limit", run(c, true, 61000));
        VoiceNote.Stopper d = new VoiceNote.Stopper();
        run(d, true, 2000); d.longer();
        eq("a long note goes on through a pause of half a minute", null, run(d, false, 30000));
        eq("a long note goes on after one minute", null, run(d, true, 60000));
        eq("a long note goes on for two hours", null, run(d, true, 7200000));
        eq("a long note stops at three hours", "limit", run(d, true, 3600000));
        java.util.TimeZone utc = java.util.TimeZone.getTimeZone("UTC"); long at = 1_798_207_500_000L; // 2026-12-25 14:05
        String nt = VoiceNote.grow("", VoiceNote.piece("14:05", "Hello all. "));
        nt = VoiceNote.grow(nt, VoiceNote.piece(null, " We start.")); nt = VoiceNote.grow(nt, VoiceNote.piece("14:20", "Next point."));
        eq("a long note is one note with a heading for each part", "## 14:05\n\nHello all. We start.\n\n## 14:20\n\nNext point.", nt);
        eq("words added to a card come after its own note", "Mine\n\n## 14:05\n\nHello", VoiceNote.grow("Mine", VoiceNote.piece("14:05", "Hello")));
        eq("the card of a long note", "Long note 25 Dec 14:05", VoiceNote.longTitle(at, utc));
        eq("the file of a long note", "2026-12-25 14.05 Long note.md", VoiceNote.fileName(at, utc));
        eq("a part of a long note is not cut early, even in a pause", false, VoiceNote.cut(899_960, 900_000, false));
        eq("a part is cut in the first pause after its length", true, VoiceNote.cut(903_000, 900_000, false));
        eq("a part is not cut inside a word", false, VoiceNote.cut(903_000, 900_000, true));
        eq("a part is cut ten seconds later when nobody pauses", true, VoiceNote.cut(910_000, 900_000, true));
        VoiceNote.Stopper e = new VoiceNote.Stopper();
        e.longer();
        eq("a long note waits for the first word longer than 8 s", null, run(e, false, 20000));
    }

    static void words() {
        java.util.TimeZone tz = java.util.TimeZone.getTimeZone("Europe/Warsaw");
        eq("a note with no words is called by its time", "Voice note 14:05", VoiceNote.plainTitle(1_795_000_000_000L - (1_795_000_000_000L % 86_400_000L) + (13 * 60 + 5) * 60_000L, tz));
        eq("18.4 s is written 0:18", "0:18", VoiceNote.length(18_400));
        eq("65 s is written 1:05", "1:05", VoiceNote.length(65_000));
        eq("a very short note is at least 0:01", "0:01", VoiceNote.length(200));
    }

    static void addWords() {
        eq("spoken words are added to the end of a note as a new paragraph", "Buy eggs\n\nand two lemons", VoiceNote.addWords("Buy eggs\n", " and two lemons "));
        eq("the first spoken words are the whole note", "two lemons", VoiceNote.addWords("", "two lemons"));
        eq("a voice note with no words leaves the note as it was", "Buy eggs", VoiceNote.addWords("Buy eggs", null));
    }

    static void backup() throws Exception {
        Backup.Snap s = T5.sample(); s.schema = 5;
        T5.table(s, "voice_notes", T5.cols("id", "card_id", "created", "ms", "text", "audio"), T5.row(1L, 2L, 5000L, 18400L, "Pay the gas bill", VoiceNote.toText(new VoiceNote.Writer(4).bytes())));
        eq("a backup with a voice note is sound for schema 5", null, Backup.check(s, 5));
        Backup.Snap back = Backup.read(Backup.write(s));
        eq("a voice note comes back from the backup with its sound unchanged", s.tables.get("voice_notes"), back.tables.get("voice_notes"));
        s.tables.get("voice_notes").rows.get(0).set(1, 9L);
        ok("a voice note of a card that is not there is refused", Backup.check(s, 5) != null);
        eq("a backup of schema 4 (no voice notes) is accepted by schema 5", null, Backup.check(T5.sample(), 5));
    }
}
