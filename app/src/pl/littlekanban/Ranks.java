package pl.littlekanban;

import java.util.ArrayList;
import java.util.List;

/**
 * The order of cards inside one column. Priority is this order and nothing else: index 0 is priority 1.
 * No Android imports, so tests/run.sh can test it on a PC.
 */
final class Ranks {
    private Ranks() {}

    /** The ids with one card moved by delta places (-1 = one higher, +1 = one lower), kept inside the list. */
    static List<Long> shift(List<Long> ids, long id, int delta) {
        int from = ids.indexOf(id);
        if (from < 0) return new ArrayList<>(ids);
        return place(ids, id, from + delta);
    }

    /** The ids with one card put at position to (clamped); a card that is not in the list is inserted. */
    static List<Long> place(List<Long> ids, long id, int to) {
        List<Long> out = new ArrayList<>(ids);
        out.remove(Long.valueOf(id));
        int at = Math.max(0, Math.min(out.size(), to));
        out.add(at, id);
        return out;
    }

    /**
     * A card taken out of one column and put at index (clamped) in another. Returns the two new orders:
     * element 0 is the source column without the card, element 1 the target column with it.
     */
    static List<List<Long>> moveBetween(List<Long> from, List<Long> to, long id, int index) {
        List<Long> src = new ArrayList<>(from);
        src.remove(Long.valueOf(id));
        List<List<Long>> out = new ArrayList<>();
        out.add(src);
        out.add(place(to, id, index));
        return out;
    }

    /** Priority level for styling: 1, 2 or 3 for the top three of the active column, 0 for every other card. */
    static int level(int index, boolean activeColumn) {
        return activeColumn && index >= 0 && index < 3 ? index + 1 : 0;
    }
}
