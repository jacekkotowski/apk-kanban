package pl.littlekanban;

import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Sends a card's words, or one recording, to another app through Android's own share sheet (PLAN.md section 21). No permission.
 * Other apps cannot play DRED, so a recording is decoded and written as AAC in an .m4a file by Android's own encoder. The file is in the
 * cache folder "share", which SendFiles lets only the chosen app read; files older than an hour go at the next share.
 */
final class Send {
    private Send() {}

    static final String TYPE = "audio/mp4";
    private static final int BITRATE = 48_000;
    private static final long HOUR = 3_600_000L, WAIT_US = 10_000;

    static File dir(Context c) { return new File(c.getCacheDir(), "share"); }

    static void text(Activity a, String title, String text) {
        open(a, new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text));
    }

    static void file(Activity a, String title, File f) {
        Uri u = Uri.parse("content://" + SendFiles.AUTHORITY + "/" + Uri.encode(f.getName()));
        Intent i = new Intent(Intent.ACTION_SEND).setType(TYPE).putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_SUBJECT, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(null, u)); // the permission to read goes with the clip
        open(a, i);
    }

    /** The share sheet, without this app itself in it. */
    private static void open(Activity a, Intent i) {
        a.startActivity(Intent.createChooser(i, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new ComponentName[]{new ComponentName(a, ShareActivity.class)}));
    }

    /** The recording as an .m4a file. Takes a moment, so call it on a thread made with DredLib.thread. */
    static File m4a(Context c, byte[] dred, String name) throws Exception {
        File d = dir(c);
        d.mkdirs();
        File[] old = d.listFiles();
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > HOUR) f.delete();
        File out = new File(d, name.replaceAll("[^A-Za-z0-9 ._-]", ".") + ".m4a");
        MediaFormat mf = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, VoiceNote.FS, 1);
        mf.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        mf.setInteger(MediaFormat.KEY_BIT_RATE, BITRATE);
        MediaCodec enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        MediaMuxer mux = null;
        boolean ok = false;
        try (DredLib.Player p = new DredLib.Player()) {
            enc.configure(mf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();
            mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            java.util.List<byte[]> blocks = VoiceNote.blocks(dred);
            int next = 0, have = 0, at = 0, track = -1;
            long sent = 0; // samples
            boolean fed = false, done = false;
            while (!done) {
                if (!fed) {
                    if (at == have && next < blocks.size()) { byte[] b = blocks.get(next++); have = p.block(b, b.length); at = 0; }
                    int in = enc.dequeueInputBuffer(WAIT_US);
                    if (in >= 0) {
                        ByteBuffer b = enc.getInputBuffer(in);
                        b.clear();
                        b.order(ByteOrder.LITTLE_ENDIAN);
                        int n = Math.min(have - at, b.remaining() / 2);
                        for (int k = 0; k < n; k++) b.putShort(p.pcm[at + k]);
                        at += n;
                        fed = at == have && next == blocks.size();
                        enc.queueInputBuffer(in, 0, n * 2, sent * 1_000_000 / VoiceNote.FS, fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                        sent += n;
                    }
                }
                int o = enc.dequeueOutputBuffer(info, fed ? WAIT_US : 0);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(enc.getOutputFormat()); mux.start(); }
                else if (o >= 0) {
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) mux.writeSampleData(track, enc.getOutputBuffer(o), info);
                    done = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    enc.releaseOutputBuffer(o, false);
                }
            }
            mux.stop(); // writes the index: without it no player opens the file
            ok = true;
        } finally {
            enc.release();
            if (mux != null) { try { mux.release(); } catch (Exception ignored) {} }
            if (!ok) out.delete();
        }
        return out;
    }
}
