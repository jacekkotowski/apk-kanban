package pl.littlekanban;

/** DRED through the app's own JNI file, on the PC (tests/dred.sh). Names are sentences; a failure exits non-zero. */
final class DT {
    static int runs, fails;
    static void ok(String n, boolean c) { runs++; if (!c) { fails++; System.out.println("FAIL " + n); } }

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

    public static void main(String[] a) throws Exception {
        ok("the library is DRED bitstream 12, as VoiceNote expects", DredLib.bitstream() == VoiceNote.BITSTREAM);
        short[] raw = speechLike(12000), clean = VoiceClip.clean(raw); // 5 s: noise, 2 s of a voice-like sound, noise
        VoiceNote.Writer w = new VoiceNote.Writer(VoiceNote.Q);
        long t0 = System.nanoTime();
        try (DredLib.Coder c = new DredLib.Coder(VoiceNote.Q)) {
            short[] f = new short[VoiceNote.FRAME];
            for (int at = 0; at + VoiceNote.FRAME <= clean.length; at += VoiceNote.FRAME) {
                System.arraycopy(clean, at, f, 0, VoiceNote.FRAME);
                int n = c.frame(f); if (n >= 0) w.block(c.buf, n);
            }
            c.finish(w::block);
        }
        double codeMs = (System.nanoTime() - t0) / 1e6;
        byte[] s = w.bytes();
        java.util.List<byte[]> blocks = VoiceNote.blocks(VoiceNote.fromText(VoiceNote.toText(s)));
        System.out.println("DRED q" + VoiceNote.Q + ": 5 s of sound -> " + blocks.size() + " blocks, " + s.length + " bytes (" + Math.round(s.length * 8 / 5.0) + " bit/s), base64 " + VoiceNote.toText(s).length() + " chars; coding took " + Math.round(codeMs) + " ms");
        ok("5 s of sound make 5 or 6 one-second blocks (the last padded with silence)", blocks.size() == 5 || blocks.size() == 6);
        ok("the stream read back through base64 has the same blocks", blocks.size() == w.blocks);
        ok("5 s at q4 is under 2 KB (got " + s.length + ")", s.length < 2048);
        short[] out = new short[blocks.size() * VoiceNote.BLOCK_SAMPLES]; int got = 0;
        t0 = System.nanoTime();
        try (DredLib.Player p = new DredLib.Player()) { for (byte[] b : blocks) { int n = p.block(b, b.length); System.arraycopy(p.pcm, 0, out, got, n); got += n; } }
        System.out.println("playing took " + Math.round((System.nanoTime() - t0) / 1e6) + " ms for " + blocks.size() + " s");
        ok("playing gives one second of samples per block", got == blocks.size() * VoiceNote.BLOCK_SAMPLES);
        int voice = peak(out, 2.0, 3.3), quiet = peak(out, 4.4, 4.9);
        System.out.println("played: peak " + voice + " in the voice, " + quiet + " in the pause after it");
        ok("the voice comes back out loud (peak " + voice + ")", voice > 3000);
        ok("the pause after it stays quiet (peak " + quiet + " against " + voice + ")", quiet * 4 < voice);
        boolean refused = false;
        try { byte[] bad = s.clone(); bad[5] = 11; VoiceNote.blocks(bad); } catch (IllegalArgumentException e) { refused = e.getMessage().contains("another version of DRED"); }
        ok("a stream of another bitstream version is refused with a sentence", refused);
        System.out.println(runs + " DRED checks, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}
