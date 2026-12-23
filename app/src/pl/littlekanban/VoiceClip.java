package pl.littlekanban;

/**
 * A short voice clip at 16 kHz mono (PLAN.md section 15, step 0): FlatRaster's voice chain run over it, a WAV file of it, its level.
 * The chain is built as FlatRaster's VoiceBridge builds it, with Codec2 Recorder's default sound settings (FlatRaster SoundSettings):
 * denoise on, floor 0.18, treble 1, rumble cut 180 Hz, consonant lift 6 dB, gate 12 dB, compressor 3, automatic level, sensitivity 5, hold 1 s;
 * 40 ms chunks (VoiceBridge.CHUNK), limiter ceiling 18000 (VoiceChain.CEILING_DRED). No Android imports.
 */
final class VoiceClip {
    private VoiceClip() {}

    static final int FS = 16000, CHUNK = 640;

    /** The clip through the voice chain, as a new array of the same length (a last part shorter than a chunk is padded with silence for the chain). */
    static short[] clean(short[] raw) {
        VoiceChain c = new VoiceChain(FS, VoiceChain.CEILING_DRED, CHUNK, true, 0.18, 1, null, 180, 6, 12, 3);
        short[] out = new short[raw.length], buf = new short[CHUNK];
        for (int at = 0; at < raw.length; at += CHUNK) {
            int n = Math.min(CHUNK, raw.length - at);
            java.util.Arrays.fill(buf, (short) 0);
            System.arraycopy(raw, at, buf, 0, n);
            c.process(buf, -100, 5, 1);
            System.arraycopy(buf, 0, out, at, n);
        }
        return out;
    }

    /** A 16-bit mono WAV file of the samples. */
    static byte[] wav(short[] s, int fs) {
        int data = s.length * 2;
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + data).put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '})
         .putInt(16).putShort((short) 1).putShort((short) 1).putInt(fs).putInt(fs * 2).putShort((short) 2).putShort((short) 16)
         .put(new byte[]{'d', 'a', 't', 'a'}).putInt(data);
        for (short v : s) b.putShort(v);
        return b.array();
    }

    /** The samples as little-endian 16-bit bytes, as a recognizer reads them from a pipe. */
    static byte[] pcm(short[] s, int from, int to) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate((to - from) * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int i = from; i < to; i++) b.putShort(s[i]);
        return b.array();
    }

    /** Peak and RMS in dBFS, rounded to whole dB; -120 for silence. */
    static int peakDb(short[] s) { int p = 0; for (short v : s) p = Math.max(p, Math.abs((int) v)); return db(p); }
    static int rmsDb(short[] s) { double q = 0; for (short v : s) q += (double) v * v; return s.length == 0 ? -120 : db(Math.sqrt(q / s.length)); }
    private static int db(double a) { return a < 1 ? -120 : (int) Math.round(20 * Math.log10(a / 32768.0)); }
}
