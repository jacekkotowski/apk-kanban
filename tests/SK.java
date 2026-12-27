package pl.littlekanban;

/** For tests/skip.py: runs a 16 kHz raw file through the long note's chain and Skip, and prints one character per 40 ms chunk: 1 coded, 0 left out
 *  (a chunk kept aside and coded later counts as coded at its own place). java -cp out_skip pl.littlekanban.SK in.raw */
final class SK {
    public static void main(String[] a) throws Exception {
        byte[] b = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[0]));
        java.nio.ShortBuffer sb = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        short[] s = new short[sb.remaining()]; sb.get(s);
        VoiceChain c = VoiceClip.chain(); Skip k = new Skip(40);
        int n = s.length / VoiceClip.CHUNK; char[] m = new char[n]; java.util.ArrayDeque<Integer> aside = new java.util.ArrayDeque<>();
        short[] buf = new short[VoiceClip.CHUNK];
        for (int i = 0; i < n; i++) {
            System.arraycopy(s, i * VoiceClip.CHUNK, buf, 0, VoiceClip.CHUNK);
            k.raw(buf); boolean v = c.process(buf, -100, 5, 1);
            int got = k.feed(buf, k.sound(c, v)).size();
            m[i] = '0';
            if (got == 0) { aside.add(i); if (aside.size() > Skip.BEFORE_MS / 40) aside.poll(); }
            else { for (int j : aside) m[j] = '1'; aside.clear(); m[i] = '1'; }
        }
        System.out.println(new String(m));
    }
}
