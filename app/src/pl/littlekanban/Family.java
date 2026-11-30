package pl.littlekanban;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rules of split cards and their families (PLAN.md sections 3, 5c, 7). No Android imports, so tests/run.sh tests them on a PC.
 *
 * A card may have steps (children); a child may have steps of its own. The actions are the LEAVES (cards with no steps);
 * a parent is never an action, it only shows "2/5" from its leaves. A leaf is finished when it sits in a column with the role done.
 * Every walk is guarded against a loop, so a damaged database cannot hang the app.
 */
final class Family {
    private Family() {}

    /**
     * The fixed palette: 8 colours assigned in creation order. Light colours have at least 4.9:1 contrast on the white card and 4.0:1 on the
     * column background (WCAG non-text 3:1); dark colours at least 5.2:1 on the dark card (#243650). The two closest colours of a palette differ
     * by CIE Lab distance 24 or more, so they stay apart for most colour-vision types. Meaning is never by colour alone: the initial letter badge says it too.
     */
    static final String[] NAMES = {"Blue", "Vermilion", "Green", "Purple", "Ochre", "Magenta", "Teal", "Slate"};
    static final String[] LIGHT = {"#1F6FB5", "#C2410C", "#1B7F4B", "#7B4FA8", "#946200", "#B0306F", "#0E7C86", "#5B6472"};
    static final String[] DARK = {"#6EB0F0", "#FF9A6B", "#5FCB8E", "#B79BEB", "#E5BF4A", "#F08DB5", "#4FD0D6", "#B4BDC9"};

    /** The colour index for a new family: the least used one so far, the lowest index on a tie. Creation order gives 0, 1, 2 ... 7, then round again. */
    static int nextColour(int[] used) {
        int[] count = new int[LIGHT.length];
        if (used != null) for (int u : used) if (u >= 0 && u < count.length) count[u]++;
        int best = 0;
        for (int i = 1; i < count.length; i++) if (count[i] < count[best]) best = i;
        return best;
    }

    /** The first letter or digit of a family's name in capitals, "?" when there is none. */
    static String initial(String name) {
        if (name != null) {
            for (int i = 0; i < name.length(); ) {
                int cp = name.codePointAt(i);
                if (Character.isLetterOrDigit(cp)) return new String(Character.toChars(Character.toUpperCase(cp)));
                i += Character.charCount(cp);
            }
        }
        return "?";
    }

    /** One card as the rules see it: its parent (null for a root) and whether it sits in a done column. */
    static final class Node {
        final long id; final Long parent; final boolean done;
        Node(long id, Long parent, boolean done) { this.id = id; this.parent = parent; this.done = done; }
    }

    private static Node get(List<Node> nodes, long id) {
        for (Node n : nodes) if (n.id == id) return n;
        return null;
    }

    private static List<Long> children(List<Node> nodes, long id) {
        List<Long> out = new ArrayList<>();
        for (Node n : nodes) if (n.parent != null && n.parent == id) out.add(n.id);
        return out;
    }

    /** True when the card has no steps of its own, that is, it is an action. */
    static boolean isLeaf(List<Node> nodes, long id) { return children(nodes, id).isEmpty(); }

    /** The leaves below a card, in the order of the list; empty when the card has no steps. The card itself is never one of them. */
    static List<Long> leaves(List<Node> nodes, long id) {
        List<Long> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        seen.add(id);
        collect(nodes, id, out, seen);
        return out;
    }

    private static void collect(List<Node> nodes, long id, List<Long> out, Set<Long> seen) {
        for (long ch : children(nodes, id)) {
            if (!seen.add(ch)) continue;
            if (children(nodes, ch).isEmpty()) out.add(ch); else collect(nodes, ch, out, seen);
        }
    }

    /**
     * The first leaf below a card that is not finished, in the order of the list (the list is in card order, so the order the steps were made in), or -1.
     * A parent shows it as "Next step" and starts it; a step that was split again is passed over for its own first open leaf.
     */
    static long firstOpenLeaf(List<Node> nodes, long id) {
        for (long l : leaves(nodes, id)) { Node n = get(nodes, l); if (n != null && !n.done) return l; }
        return -1;
    }

    /** {finished leaves, all leaves} below a card. All leaves = 0 means it is not a parent. */
    static int[] progress(List<Node> nodes, long id) {
        List<Long> ls = leaves(nodes, id);
        int done = 0;
        for (long l : ls) { Node n = get(nodes, l); if (n != null && n.done) done++; }
        return new int[]{done, ls.size()};
    }

    /** Every card below this one, at any depth. */
    static List<Long> descendants(List<Node> nodes, long id) {
        List<Long> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        seen.add(id);
        List<Long> todo = new ArrayList<>(children(nodes, id));
        while (!todo.isEmpty()) {
            long c = todo.remove(0);
            if (!seen.add(c)) continue;
            out.add(c);
            todo.addAll(children(nodes, c));
        }
        return out;
    }

    /** The top card of a card's chain of parents (the card itself when it has none). */
    static long root(List<Node> nodes, long id) {
        Set<Long> seen = new HashSet<>();
        long cur = id;
        while (seen.add(cur)) {
            Node n = get(nodes, cur);
            if (n == null || n.parent == null) return cur;
            cur = n.parent;
        }
        return cur;
    }

    /** True when making newParent the parent of card would make the card its own ancestor (or leave a loop). A card is never its own parent. */
    static boolean wouldCycle(List<Node> nodes, long card, long newParent) {
        if (card == newParent) return true;
        Set<Long> seen = new HashSet<>();
        Long cur = newParent;
        while (cur != null) {
            if (cur == card || !seen.add(cur)) return true;
            Node n = get(nodes, cur);
            cur = n == null ? null : n.parent;
        }
        return false;
    }

    /**
     * After a card was finished: the nearest parent above it whose leaves are now all finished and which is not finished itself, else -1.
     * That is the card the app may offer to finish too.
     */
    static long parentToFinish(List<Node> nodes, long finished) {
        Node n = get(nodes, finished);
        if (n == null || !n.done) return -1;
        Set<Long> seen = new HashSet<>();
        seen.add(finished);
        Long cur = n.parent;
        while (cur != null && seen.add(cur)) {
            Node p = get(nodes, cur);
            if (p == null) return -1;
            int[] pr = progress(nodes, cur);
            if (pr[1] == 0 || pr[0] < pr[1]) return -1; // an ancestor with open leaves: nothing above it can be complete either
            if (!p.done) return cur;
            cur = p.parent;
        }
        return -1;
    }
}
