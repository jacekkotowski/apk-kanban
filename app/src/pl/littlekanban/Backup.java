package pl.littlekanban;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The backup file (PLAN.md section 7): every table, as JSON, lossless, with the schema version, the app version and the export time.
 * Writing, reading and checking a backup are pure functions of plain values (no Android imports, no org.json), so tests/run.sh proves
 * that what is written is read back identical, and that a damaged or newer file is refused before anything is replaced.
 *
 * Shape: {"format":"little-kanban-backup","schema":6,"app":"...","exported":"ISO time","exported_ms":N,
 *         "tables":{"cards":{"columns":["id",...],"rows":[[1,...],...]}, ...}}
 * A value is null, a whole number, a decimal number or text (the database holds nothing else).
 */
final class Backup {
    private Backup() {}

    static final String FORMAT = "little-kanban-backup";
    /** Insert order (parents before children); a restore deletes in the reverse order. */
    static final String[] TABLES = {"boards", "families", "columns", "cards", "voice_notes", "card_events", "work_sessions", "work_intervals", "session_corrections", "prefs"};

    private static final Map<String, List<String>> KNOWN = new HashMap<>();
    static {
        KNOWN.put("boards", Arrays.asList("id", "name", "ord", "created"));
        KNOWN.put("families", Arrays.asList("id", "name", "colour", "created"));
        KNOWN.put("columns", Arrays.asList("id", "board_id", "name", "role", "ord", "wip_limit", "archived"));
        KNOWN.put("cards", Arrays.asList("id", "board_id", "column_id", "rank", "parent_id", "family_id", "title", "note", "created", "started", "done", "archived", "next_step", "due")); // due: v6
        KNOWN.put("card_events", Arrays.asList("id", "card_id", "at", "type", "from_col", "to_col", "from_rank", "to_rank", "info"));
        KNOWN.put("work_sessions", Arrays.asList("id", "card_id", "mode", "planned_s", "started_wall", "run_since_wall", "active_s", "ended_wall", "status", "note", "run_wall", "run_elapsed", "boot_count", "last_seen_wall", "memo"));
        KNOWN.put("work_intervals", Arrays.asList("id", "session_id", "start_wall", "end_wall", "secs"));
        KNOWN.put("session_corrections", Arrays.asList("id", "session_id", "at", "old_active_s", "new_active_s", "reason"));
        KNOWN.put("prefs", Arrays.asList("k", "v"));
        KNOWN.put("voice_notes", Arrays.asList("id", "card_id", "created", "ms", "text", "audio")); // v5: the sound as base64 DRED (VoiceNote)
    }

    static final class Table {
        final List<String> cols; final List<List<Object>> rows = new ArrayList<>();
        Table(List<String> cols) { this.cols = cols; }
        @Override public boolean equals(Object o) { return o instanceof Table && cols.equals(((Table) o).cols) && rows.equals(((Table) o).rows); }
        @Override public int hashCode() { return cols.hashCode() * 31 + rows.hashCode(); }
    }

    static final class Snap {
        int schema; String app = ""; String exported = ""; long exportedMs;
        final Map<String, Table> tables = new LinkedHashMap<>();
        int count(String table) { Table t = tables.get(table); return t == null ? 0 : t.rows.size(); }
    }

    // ---------- writing ----------
    static String write(Snap s) {
        StringBuilder b = new StringBuilder(1 << 16);
        b.append("{\n\"format\":").append(quote(FORMAT)).append(",\n\"schema\":").append(s.schema).append(",\n\"app\":").append(quote(s.app))
                .append(",\n\"exported\":").append(quote(s.exported)).append(",\n\"exported_ms\":").append(s.exportedMs).append(",\n\"tables\":{");
        boolean firstT = true;
        for (Map.Entry<String, Table> e : s.tables.entrySet()) {
            if (!firstT) b.append(',');
            firstT = false;
            b.append("\n").append(quote(e.getKey())).append(":{\"columns\":[");
            for (int i = 0; i < e.getValue().cols.size(); i++) { if (i > 0) b.append(','); b.append(quote(e.getValue().cols.get(i))); }
            b.append("],\"rows\":[");
            boolean firstR = true;
            for (List<Object> row : e.getValue().rows) {
                if (!firstR) b.append(',');
                firstR = false;
                b.append("\n[");
                for (int i = 0; i < row.size(); i++) { if (i > 0) b.append(','); value(b, row.get(i)); }
                b.append(']');
            }
            b.append("]}");
        }
        return b.append("\n}\n}\n").toString();
    }

    private static void value(StringBuilder b, Object v) {
        if (v == null) b.append("null");
        else if (v instanceof String) b.append(quote((String) v));
        else if (v instanceof Double) { double d = (Double) v; b.append(Double.isNaN(d) || Double.isInfinite(d) ? "null" : Double.toString(d)); }
        else b.append(((Number) v).longValue());
    }

    /** A JSON string literal. Only the quote, the backslash and the control characters are escaped; every other character is kept as it is. */
    static String quote(String s) {
        StringBuilder b = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    // ---------- reading ----------
    static Snap read(String json) throws Exception {
        Object root;
        try { root = new Parser(json).document(); }
        catch (StackOverflowError e) { throw new Exception("This file is not a Little Kanban backup (too deeply nested)"); }
        if (!(root instanceof Map)) throw new Exception("This file is not a Little Kanban backup");
        Map<?, ?> m = (Map<?, ?>) root;
        if (!FORMAT.equals(m.get("format"))) throw new Exception("This file is not a Little Kanban backup");
        Snap s = new Snap();
        Object sc = m.get("schema");
        if (!(sc instanceof Long)) throw new Exception("The backup has no schema version");
        s.schema = (int) (long) (Long) sc;
        s.app = m.get("app") instanceof String ? (String) m.get("app") : "";
        s.exported = m.get("exported") instanceof String ? (String) m.get("exported") : "";
        s.exportedMs = m.get("exported_ms") instanceof Long ? (Long) m.get("exported_ms") : 0;
        if (!(m.get("tables") instanceof Map)) throw new Exception("The backup has no tables");
        for (Map.Entry<?, ?> e : ((Map<?, ?>) m.get("tables")).entrySet()) {
            String name = (String) e.getKey();
            if (!(e.getValue() instanceof Map)) throw new Exception("Table " + name + " is damaged");
            Map<?, ?> t = (Map<?, ?>) e.getValue();
            if (!(t.get("columns") instanceof List) || !(t.get("rows") instanceof List)) throw new Exception("Table " + name + " is damaged");
            List<String> cols = new ArrayList<>();
            for (Object c : (List<?>) t.get("columns")) { if (!(c instanceof String)) throw new Exception("Table " + name + " has a damaged column list"); cols.add((String) c); }
            Table tb = new Table(cols);
            for (Object r : (List<?>) t.get("rows")) {
                if (!(r instanceof List) || ((List<?>) r).size() != cols.size()) throw new Exception("Table " + name + " has a row of the wrong length");
                List<Object> row = new ArrayList<>();
                for (Object v : (List<?>) r) {
                    if (v != null && !(v instanceof Long) && !(v instanceof Double) && !(v instanceof String)) throw new Exception("Table " + name + " has a value that is not a number or text");
                    row.add(v);
                }
                tb.rows.add(row);
            }
            s.tables.put(name, tb);
        }
        return s;
    }

    // ---------- checking ----------
    /** Why this backup must not be restored here, or null when it is sound. schemaNow is this app's database version. Nothing is written by this. */
    static String check(Snap s, int schemaNow) {
        if (s.schema < 1) return "The backup has no usable schema version";
        if (s.schema > schemaNow) return "This backup was made by a newer version of Little Kanban (schema " + s.schema + "); update the app first";
        for (Map.Entry<String, Table> e : s.tables.entrySet()) {
            List<String> known = KNOWN.get(e.getKey());
            if (known == null) return "The backup has a table this version does not know: " + e.getKey();
            for (String c : e.getValue().cols) if (!known.contains(c)) return "Table " + e.getKey() + " has a column this version does not know: " + c;
            if (!e.getValue().cols.contains(e.getKey().equals("prefs") ? "k" : "id")) return "Table " + e.getKey() + " has no key column";
        }
        if (s.count("boards") < 1) return "The backup has no board";
        if (s.count("columns") < 1) return "The backup has no columns";
        Map<String, Set<Object>> ids = new HashMap<>();
        for (String t : TABLES) {
            Table tb = s.tables.get(t);
            Set<Object> set = new HashSet<>();
            ids.put(t, set);
            if (tb == null) continue;
            int k = tb.cols.indexOf(t.equals("prefs") ? "k" : "id");
            for (List<Object> row : tb.rows) {
                Object id = row.get(k);
                if (id == null || (t.equals("prefs") ? !(id instanceof String) : !(id instanceof Long))) return "Table " + t + " has a row without a valid key";
                if (!set.add(id)) return "Table " + t + " has the same key twice: " + id;
            }
        }
        String bad;
        if ((bad = refs(s, ids, "columns", "board_id", "boards", false)) != null) return bad;
        if ((bad = refs(s, ids, "cards", "board_id", "boards", false)) != null) return bad;
        if ((bad = refs(s, ids, "cards", "column_id", "columns", false)) != null) return bad;
        if ((bad = refs(s, ids, "cards", "parent_id", "cards", true)) != null) return bad;
        if ((bad = refs(s, ids, "cards", "family_id", "families", true)) != null) return bad;
        if ((bad = refs(s, ids, "card_events", "card_id", "cards", false)) != null) return bad;
        if ((bad = refs(s, ids, "voice_notes", "card_id", "cards", false)) != null) return bad;
        if ((bad = refs(s, ids, "work_sessions", "card_id", "cards", false)) != null) return bad;
        if ((bad = refs(s, ids, "work_intervals", "session_id", "work_sessions", false)) != null) return bad;
        if ((bad = refs(s, ids, "session_corrections", "session_id", "work_sessions", false)) != null) return bad;
        Table cols = s.tables.get("columns");
        if (cols != null && cols.cols.contains("role")) {
            int k = cols.cols.indexOf("role");
            for (List<Object> row : cols.rows) if (!(row.get(k) instanceof String) || !Flow.validRole((String) row.get(k))) return "A column has a role this version does not know";
        }
        Table ws = s.tables.get("work_sessions");
        if (ws != null && ws.cols.contains("status")) {
            int k = ws.cols.indexOf("status"), open = 0;
            for (List<Object> row : ws.rows) if ("active".equals(row.get(k)) || "paused".equals(row.get(k))) open++;
            if (open > 1) return "The backup has more than one focus running";
        }
        Table cd = s.tables.get("cards");
        if (cd != null && cd.cols.contains("parent_id")) { // a card must never be its own ancestor
            int ki = cd.cols.indexOf("id"), kp = cd.cols.indexOf("parent_id");
            Map<Object, Object> parent = new HashMap<>();
            for (List<Object> row : cd.rows) if (row.get(kp) != null) parent.put(row.get(ki), row.get(kp));
            for (Object start : parent.keySet()) {
                Set<Object> seen = new HashSet<>();
                Object cur = start;
                while (cur != null) { if (!seen.add(cur)) return "Cards are steps of each other in a circle"; cur = parent.get(cur); }
            }
        }
        return null;
    }

    private static String refs(Snap s, Map<String, Set<Object>> ids, String table, String col, String target, boolean nullable) {
        Table tb = s.tables.get(table);
        if (tb == null || !tb.cols.contains(col)) return nullable || tb == null ? null : "Table " + table + " has no column " + col;
        int k = tb.cols.indexOf(col);
        for (List<Object> row : tb.rows) {
            Object v = row.get(k);
            if (v == null) { if (nullable) continue; return "Table " + table + " has an empty " + col; }
            if (!ids.get(target).contains(v)) return "Table " + table + " points to a missing " + target + " row (" + col + " = " + v + ")";
        }
        return null;
    }

    // ---------- the small JSON parser ----------
    private static final class Parser {
        private final String s; private int i = 0;
        Parser(String s) { this.s = s; }

        Object document() throws Exception {
            skip();
            if (i < s.length() && s.charAt(i) == '﻿') { i++; skip(); }
            Object v = value(0);
            skip();
            if (i != s.length()) throw new Exception("This file is not a Little Kanban backup (text after the end)");
            return v;
        }

        private void skip() { while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\n' || s.charAt(i) == '\r' || s.charAt(i) == '\t')) i++; }

        private Exception bad(String what) { return new Exception("This file is not a Little Kanban backup (" + what + " at position " + i + ")"); }

        private Object value(int depth) throws Exception {
            if (depth > 12) throw bad("too deep");
            skip();
            if (i >= s.length()) throw bad("it ends too early");
            char c = s.charAt(i);
            if (c == '{') {
                i++;
                Map<String, Object> m = new LinkedHashMap<>();
                skip();
                if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    skip();
                    if (i >= s.length() || s.charAt(i) != '"') throw bad("a name was expected");
                    String k = string();
                    skip();
                    if (i >= s.length() || s.charAt(i) != ':') throw bad("a colon was expected");
                    i++;
                    m.put(k, value(depth + 1));
                    skip();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
                    throw bad("a comma or } was expected");
                }
            }
            if (c == '[') {
                i++;
                List<Object> l = new ArrayList<>();
                skip();
                if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    l.add(value(depth + 1));
                    skip();
                    if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                    if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
                    throw bad("a comma or ] was expected");
                }
            }
            if (c == '"') return string();
            if (s.startsWith("null", i)) { i += 4; return null; }
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (c == '-' || (c >= '0' && c <= '9')) {
                int st = i;
                while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
                String n = s.substring(st, i);
                try {
                    if (n.indexOf('.') >= 0 || n.indexOf('e') >= 0 || n.indexOf('E') >= 0) return Double.valueOf(n);
                    return Long.valueOf(n);
                } catch (NumberFormatException e) { throw bad("a number is damaged"); }
            }
            throw bad("an unexpected character");
        }

        private String string() throws Exception {
            i++; // the opening quote
            StringBuilder b = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                if (i >= s.length()) break;
                char e = s.charAt(i++);
                switch (e) {
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    case '/': b.append('/'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'n': b.append('\n'); break;
                    case 'r': b.append('\r'); break;
                    case 't': b.append('\t'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw bad("a \\u escape is cut");
                        try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (NumberFormatException x) { throw bad("a \\u escape is damaged"); }
                        i += 4;
                        break;
                    default: throw bad("an unknown escape");
                }
            }
            throw bad("a text is not closed");
        }
    }
}
