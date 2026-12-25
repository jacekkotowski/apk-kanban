package pl.littlekanban;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * A voice note (PLAN.md section 15, phase J): the rules that need no Android. The sound is kept as a DRED stream in the .dred layout of
 * Codec2 Recorder and FlatRaster (Dred.java there): an 8-byte header ("DRED", format 1, DRED bitstream version, quality q, 50 frames a
 * block), then blocks of one second, each a 2-byte length (big endian) and that many bytes; length 0 is a second of silence. The database
 * keeps the stream as base64 text, so the backup (numbers and text only) carries it unchanged.
 * Also: when a recording stops by itself (Stopper), the title of a note without words, and how a length is written.
 */
final class VoiceNote {
    private VoiceNote() {}

    static final int FS = 16000, FRAME = 320, CHUNK = 2 * FRAME, BLOCK_FRAMES = 50, BLOCK_SAMPLES = FRAME * BLOCK_FRAMES, HEADER = 8, FORMAT = 1;
    /** DRED_EXPERIMENTAL_VERSION of third_party/opus-1.6.1 (dnn/dred_config.h); a stream with another number can't be played by this library. */
    static final int BITSTREAM = 12;
    /** DRED_MAX_DATA_SIZE: no block is longer. */
    static final int MAX_BLOCK = 1000;
    /** "best" of the recorder's four levels (about 1330 bit/s, so a minute is about 10 KB); notes are short and are listened to again. */
    static final int Q = 4;
    /** A long note (the widget's "Long note", PLAN.md 19) has no pause rule and is at most ten minutes: about 100 KB. */
    static final int LONG_MS = 600_000;
    /** A note is at most a minute; it stops itself after this much quiet once speech was heard, or when nothing was said at the start. */
    static final int MAX_MS = 60_000, QUIET_MS = 1500, NOTHING_MS = 8000;

    static byte[] header(int q) { return new byte[]{'D', 'R', 'E', 'D', FORMAT, BITSTREAM, (byte) q, BLOCK_FRAMES}; }

    /** Collects the blocks the coder gives into one stream. */
    static final class Writer {
        private final ByteArrayOutputStream o = new ByteArrayOutputStream(16384);
        int blocks;
        Writer(int q) { byte[] h = header(q); o.write(h, 0, h.length); }
        void block(byte[] b, int n) {
            if (n < 0 || n > MAX_BLOCK) throw new IllegalArgumentException("a DRED block of " + n + " bytes");
            o.write(n >> 8); o.write(n & 255); o.write(b, 0, n); blocks++;
        }
        byte[] bytes() { return o.toByteArray(); }
    }

    /** The blocks of a stream, in order; a block cut short at the end is left out. Throws with a sentence for a stream this app can't play. */
    static List<byte[]> blocks(byte[] s) {
        if (s == null || s.length < HEADER || s[0] != 'D' || s[1] != 'R' || s[2] != 'E' || s[3] != 'D') throw new IllegalArgumentException("This is not a DRED voice note.");
        if (s[4] != FORMAT || s[5] != BITSTREAM) throw new IllegalArgumentException("This voice note was made by another version of DRED (format " + s[4] + ", bitstream " + s[5] + ") and can't be played here.");
        if (s[7] != BLOCK_FRAMES) throw new IllegalArgumentException("This voice note is damaged.");
        List<byte[]> out = new ArrayList<>();
        int p = HEADER;
        while (p + 2 <= s.length) {
            int n = (s[p] & 255) << 8 | (s[p + 1] & 255);
            if (n > MAX_BLOCK) throw new IllegalArgumentException("This voice note is damaged after " + out.size() + " seconds.");
            if (p + 2 + n > s.length) break;
            out.add(java.util.Arrays.copyOfRange(s, p + 2, p + 2 + n));
            p += 2 + n;
        }
        return out;
    }

    static String toText(byte[] s) { return java.util.Base64.getEncoder().encodeToString(s); }
    static byte[] fromText(String t) { return java.util.Base64.getDecoder().decode(t); }

    /** Decides when a recording ends by itself; fed once per chunk with the voice chain's "voice now" and the chunk's length. */
    static final class Stopper {
        private volatile boolean longer; // set by a tap, read by the recording
        private boolean heard; private int quiet, total;
        /** From now on it is a long note: pauses do not end it, only Stop or LONG_MS. */
        void longer() { longer = true; }
        /** null to go on, else why it stops: "quiet" (speech, then QUIET_MS of none), "nothing" (no speech in NOTHING_MS), "limit" (MAX_MS, LONG_MS for a long note). */
        String feed(boolean voice, int ms) {
            total += ms;
            if (voice) { heard = true; quiet = 0; } else quiet += ms;
            if (longer) return total >= LONG_MS ? "limit" : null;
            if (total >= MAX_MS) return "limit";
            if (heard && quiet >= QUIET_MS) return "quiet";
            if (!heard && total >= NOTHING_MS) return "nothing";
            return null;
        }
        boolean heard() { return heard; }
    }

    /** The title of a note with no words: "Voice note 14:05". */
    static String plainTitle(long wall, java.util.TimeZone tz) {
        java.util.Calendar c = java.util.Calendar.getInstance(tz); c.setTimeInMillis(wall);
        return String.format(java.util.Locale.US, "Voice note %02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
    }

    /** A length as m:ss, rounded to the nearest second, at least 0:01. */
    static String length(long ms) { long s = Math.max(1, Math.round(ms / 1000.0)); return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60); }

    /** A card's note with the words of a voice note added at its end, as a paragraph of their own (PLAN.md 16). */
    static String addWords(String note, String words) {
        String n = note == null ? "" : note.trim(), w = words == null ? "" : words.trim();
        return n.isEmpty() ? w : w.isEmpty() ? n : n + "\n\n" + w;
    }
}
