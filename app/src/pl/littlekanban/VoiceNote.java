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
    /** A long note (PLAN.md 19, 22) has no pause rule and is at most three hours; every PART_MS of it is saved as a recording of its own (about 150 KB), in a pause
     *  when there is one within CUT_MS, so little is lost if the phone gives up, and no row is too large to read (a database window holds 2 MB). */
    static final int LONG_MS = 3 * 3_600_000, PART_MS = 900_000, CUT_MS = 10_000;
    static boolean cut(long ms, long part, boolean voice) { return ms >= part && (!voice || ms >= part + CUT_MS); }
    /** A note is at most a minute; it stops itself after this much quiet once speech was heard, or when nothing was said at the start. */
    static final int MAX_MS = 60_000, QUIET_MS = 1500, NOTHING_MS = 8000;
    static final int TASK_MS = 300_000, TASK_QUIET_MS = 4000; // the orange widget's spoken task (0.8.0-beta8)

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
        private boolean task; // the orange widget's task: pauses to think are allowed (0.8.0-beta8)
        private boolean heard; private int quiet, total;
        /** From now on it is a long note: pauses do not end it, only Stop or LONG_MS. */
        void longer() { longer = true; }
        /** A spoken task: it ends after TASK_QUIET_MS of quiet, or at TASK_MS. */
        void task() { task = true; }
        /** null to go on, else why it stops: "quiet" (speech, then QUIET_MS of none), "nothing" (no speech in NOTHING_MS), "limit" (MAX_MS, LONG_MS for a long note). */
        String feed(boolean voice, int ms) {
            total += ms;
            if (voice) { heard = true; quiet = 0; } else quiet += ms;
            if (longer) return total >= LONG_MS ? "limit" : null;
            if (task) return total >= TASK_MS ? "limit" : heard && quiet >= TASK_QUIET_MS ? "quiet" : !heard && total >= NOTHING_MS ? "nothing" : null;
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

    /** The words of a long note as they are added: the first ones of a part under a heading with its time ("## 14:05"), which folds in the note. */
    static String piece(String heading, String words) { return heading == null ? " " + words.trim() : "\n\n## " + heading + "\n\n" + words.trim(); }
    static String grow(String note, String piece) { return ((note == null ? "" : note.trim()) + piece).trim(); }
    /** "14:05". */
    static String clock(long wall, java.util.TimeZone tz) { return plainTitle(wall, tz).substring("Voice note ".length()); }
    /** "Long note 25 Dec 14:05": the card, and the heading in its file. */
    static String longTitle(long wall, java.util.TimeZone tz) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("d MMM", java.util.Locale.US); f.setTimeZone(tz);
        return "Long note " + f.format(new java.util.Date(wall)) + " " + clock(wall, tz);
    }
    /** "2026-12-25 14.05 Long note.md": sorts by time; a colon is not allowed in a file name everywhere. */
    static String fileName(long wall, java.util.TimeZone tz) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm", java.util.Locale.US); f.setTimeZone(tz);
        return f.format(new java.util.Date(wall)) + " Long note.md";
    }

    /** A card's note with the words of a voice note added at its end, as a paragraph of their own (PLAN.md 16). */
    static String addWords(String note, String words) {
        String n = note == null ? "" : note.trim(), w = words == null ? "" : words.trim();
        return n.isEmpty() ? w : w.isEmpty() ? n : n + "\n\n" + w;
    }
}
