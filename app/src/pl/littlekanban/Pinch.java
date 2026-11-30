package pl.littlekanban;

/** Card density of the whole board, from a two-finger pinch or the menu. No Android imports. */
final class Pinch {
    private Pinch() {}

    static final int MIN = 70, MAX = 170, STEP = 10, EFF_MIN = 70, EFF_MAX = 250;

    /** A size in percent kept between MIN and MAX. */
    static int clamp(int pct) { return Math.max(MIN, Math.min(MAX, pct)); }

    /**
     * The size during a pinch: the size when the fingers went down times how far they moved apart (scale, 1 = not at all),
     * in steps of 10%, so the text reflows only a few times per pinch.
     */
    static int zoomFor(int start, float scale) {
        if (!(scale > 0) || Float.isInfinite(scale)) return clamp(start);
        return clamp(Math.round(start * scale / STEP) * STEP);
    }

    /**
     * What the WebView text zoom must be: the pinch density times the phone's font size setting (1 = normal, 1.3 = large),
     * kept between 70% and 250%. A broken font scale counts as 1.
     */
    static int effective(int density, float fontScale) {
        float f = (fontScale > 0 && !Float.isInfinite(fontScale)) ? fontScale : 1f;
        return Math.max(EFF_MIN, Math.min(EFF_MAX, Math.round(clamp(density) * f)));
    }
}
