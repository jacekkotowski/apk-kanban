package pl.littlekanban;

/**
 * Measured, not in the app (PLAN.md 24c: missed its rule by a hair; the owner decides). A long note would leave out long silences (PLAN.md 24): fed each 40 ms chunk after the voice chain, it says which chunks to code.
 * Everything up to HOLD_MS after the last sound is coded; then nothing, but the last BEFORE_MS is kept aside and coded first when sound
 * comes back, so the start of a word is not cut. Sound: the chain hears a voice, or its noise gate is open, or the microphone's sound, above
 * 180 Hz as the chain's rumble cut, is LOUDER_DB above the room's quiet (PLAN.md 24b, 24c: the chain's detector alone missed a distant reply). No Android imports.
 */
final class Skip {
    static final int HOLD_MS = Integer.getInteger("skip.hold", 3000), BEFORE_MS = 1000;
    /** The gate's gain above which it counts as open (it is 1 open, 0.25 closed with the 12 dB gate). */
    static final double OPEN = 0.5;
    private final int hold, before, chunkMs;
    private final java.util.ArrayDeque<short[]> aside = new java.util.ArrayDeque<>();
    private int quiet, seen;
    static final double LOUDER_DB = 6;
    private final double[] raw = new double[750]; private double floor = -1; // 30 s of raw chunk levels, and their 10th percentile
    private boolean loud;
    private double z1, z2; private final double b0, b1, b2, a1, a2;                  // the chain's 180 Hz high-pass (VoiceChain), for the level only
    /** How much sound was left out so far. */
    long skippedMs;

    Skip(int chunkMs) {
        this.chunkMs = chunkMs; hold = HOLD_MS / chunkMs; before = BEFORE_MS / chunkMs;
        double w = 2 * Math.PI * 180 / VoiceClip.FS, al = Math.sin(w) / (2 * Math.sqrt(0.5)), c = Math.cos(w), a0 = 1 + al;
        b0 = (1 + c) / 2 / a0; b1 = -(1 + c) / a0; b2 = b0; a1 = -2 * c / a0; a2 = (1 - al) / a0;
    }

    /** Called with each chunk as the microphone gave it, before the chain changes it: is it, above 180 Hz, LOUDER_DB above the room's quiet. */
    boolean raw(short[] chunk) {
        double e = 0;
        for (short s0 : chunk) { double v = s0, y = b0 * v + z1; z1 = b1 * v - a1 * y + z2; z2 = b2 * v - a2 * y; e += y * y; }
        double db = 10 * Math.log10(e / chunk.length + 1);
        raw[seen % raw.length] = db; seen++;
        if (floor < 0 || seen % 25 == 0) { int n = Math.min(seen, raw.length); double[] c = java.util.Arrays.copyOf(raw, n); java.util.Arrays.sort(c); floor = c[n / 10]; }
        return loud = seen > 10 && db > floor + LOUDER_DB;
    }

    /** Is there sound worth keeping in the chunk the chain has just processed (raw() was called for it first). */
    boolean sound(VoiceChain c, boolean voice) { return voice || c.gateG > OPEN || loud; }

    /** The chunks to code now, in order: none while a long silence is left out, else what was kept aside and then this one (copied). */
    java.util.List<short[]> feed(short[] chunk, boolean sound) {
        java.util.List<short[]> out = new java.util.ArrayList<>(1);
        if (sound) { quiet = 0; out.addAll(aside); aside.clear(); out.add(chunk.clone()); return out; }
        if (++quiet <= hold) { out.add(chunk.clone()); return out; }
        aside.add(chunk.clone());
        if (aside.size() > before) { aside.poll(); skippedMs += chunkMs; }
        return out;
    }
}
