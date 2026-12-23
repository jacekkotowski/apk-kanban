package pl.littlekanban;

/** Step 0 of voice notes (PLAN.md section 15): FlatRaster's voice chain at 16 kHz on synthetic sound (VoiceClip). */
final class T10 {
    private T10() {}

    static void eq(String n, Object w, Object g) { T.eq(n, w, g); }
    static void ok(String n, boolean c) { T.eq(n, true, c); }

    static void run() { wav(); chain(); }

    static void wav() {
        byte[] w = VoiceClip.wav(new short[]{1, -2, 32767}, 16000);
        eq("a WAV of 3 samples is 44 bytes of header and 6 of sound", 50, w.length);
        eq("the WAV says 16000 samples a second", 16000, (w[24] & 255) | (w[25] & 255) << 8 | (w[26] & 255) << 16);
        eq("the WAV's sound is little-endian (-2 is FE FF)", "fe ff", String.format("%02x %02x", w[46] & 255, w[47] & 255));
        byte[] p = VoiceClip.pcm(new short[]{0, 256, 0}, 1, 2);
        eq("the pipe bytes of 256 are 00 01", "00 01", String.format("%02x %02x", p[0] & 255, p[1] & 255));
        eq("silence is -120 dBFS", -120, VoiceClip.peakDb(new short[100]));
        eq("full scale is 0 dBFS", 0, VoiceClip.peakDb(new short[]{-32768}));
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
}
