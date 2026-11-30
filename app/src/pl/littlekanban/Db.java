package pl.littlekanban;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The board in SQLite. Schema version 1 is the first one; later versions only add (see PLAN.md, data model).
 * Every change of a card writes a row to card_events, so statistics can be computed from history later.
 */
final class Db extends SQLiteOpenHelper {
    static final int VERSION = 1;
    private static Db one;

    static synchronized Db get(Context c) {
        if (one == null) one = new Db(c.getApplicationContext());
        return one;
    }

    private Db(Context c) { super(c, "kanban.db", null, VERSION); }

    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE boards(id INTEGER PRIMARY KEY, name TEXT NOT NULL, ord INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)");
        // role: backlog, active, blocked, done or custom. Behaviour and statistics read the role, never the name.
        db.execSQL("CREATE TABLE columns(id INTEGER PRIMARY KEY, board_id INTEGER NOT NULL REFERENCES boards(id), name TEXT NOT NULL, role TEXT NOT NULL DEFAULT 'custom', ord INTEGER NOT NULL, wip_limit INTEGER, archived INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE families(id INTEGER PRIMARY KEY, name TEXT, colour INTEGER NOT NULL, created INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE cards(id INTEGER PRIMARY KEY, board_id INTEGER NOT NULL REFERENCES boards(id), column_id INTEGER NOT NULL REFERENCES columns(id), rank INTEGER NOT NULL,"
                + " parent_id INTEGER REFERENCES cards(id), family_id INTEGER REFERENCES families(id), title TEXT NOT NULL, note TEXT NOT NULL DEFAULT '',"
                + " created INTEGER NOT NULL, started INTEGER, done INTEGER, archived INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX cards_col ON cards(column_id, rank)");
        db.execSQL("CREATE TABLE card_events(id INTEGER PRIMARY KEY, card_id INTEGER NOT NULL REFERENCES cards(id), at INTEGER NOT NULL, type TEXT NOT NULL,"
                + " from_col INTEGER, to_col INTEGER, from_rank INTEGER, to_rank INTEGER, info TEXT)");
        db.execSQL("CREATE INDEX events_card ON card_events(card_id, at)");
        // status: active, paused, done, stopped, uncertain. At most one row may be active or paused (index below).
        db.execSQL("CREATE TABLE work_sessions(id INTEGER PRIMARY KEY, card_id INTEGER NOT NULL REFERENCES cards(id), mode TEXT NOT NULL, planned_s INTEGER,"
                + " started_wall INTEGER NOT NULL, run_since_wall INTEGER, active_s INTEGER NOT NULL DEFAULT 0, ended_wall INTEGER, status TEXT NOT NULL, note TEXT)");
        db.execSQL("CREATE UNIQUE INDEX one_open_session ON work_sessions((1)) WHERE status IN ('active','paused')");
        db.execSQL("CREATE TABLE session_corrections(id INTEGER PRIMARY KEY, session_id INTEGER NOT NULL REFERENCES work_sessions(id), at INTEGER NOT NULL,"
                + " old_active_s INTEGER NOT NULL, new_active_s INTEGER NOT NULL, reason TEXT)");
        db.execSQL("CREATE TABLE prefs(k TEXT PRIMARY KEY, v TEXT)");
        long now = System.currentTimeMillis();
        ContentValues b = new ContentValues();
        b.put("name", "My board"); b.put("created", now);
        long board = db.insert("boards", null, b);
        String[][] cols = {{"Backlog", "backlog"}, {"Do Now", "active"}, {"Blocked", "blocked"}, {"Done", "done"}};
        for (int i = 0; i < cols.length; i++) {
            ContentValues c = new ContentValues();
            c.put("board_id", board); c.put("name", cols[i][0]); c.put("role", cols[i][1]); c.put("ord", i);
            if ("active".equals(cols[i][1])) c.put("wip_limit", 3);
            db.insert("columns", null, c);
        }
    }

    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) { /* additive migrations go here, one block per version */ }

    /** The first board with its columns and their cards in order, as JSON for the page. */
    synchronized String boardJson() throws Exception {
        SQLiteDatabase db = getReadableDatabase();
        JSONObject out = new JSONObject();
        long board;
        try (Cursor c = db.rawQuery("SELECT id, name FROM boards ORDER BY ord, id LIMIT 1", null)) {
            if (!c.moveToFirst()) return "{}";
            board = c.getLong(0);
            out.put("id", board).put("name", c.getString(1));
        }
        JSONArray cols = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT id, name, role, wip_limit FROM columns WHERE board_id=? AND archived=0 ORDER BY ord", new String[]{"" + board})) {
            while (c.moveToNext()) {
                JSONObject col = new JSONObject().put("id", c.getLong(0)).put("name", c.getString(1)).put("role", c.getString(2));
                if (!c.isNull(3)) col.put("wip", c.getInt(3));
                JSONArray cards = new JSONArray();
                try (Cursor k = db.rawQuery("SELECT id, title, note, parent_id, family_id FROM cards WHERE column_id=? AND archived=0 ORDER BY rank", new String[]{"" + c.getLong(0)})) {
                    while (k.moveToNext()) {
                        JSONObject card = new JSONObject().put("id", k.getLong(0)).put("title", k.getString(1)).put("note", k.getString(2));
                        if (!k.isNull(3)) card.put("parent", k.getLong(3));
                        if (!k.isNull(4)) card.put("family", k.getLong(4));
                        cards.put(card);
                    }
                }
                col.put("cards", cards);
                cols.put(col);
            }
        }
        return out.put("columns", cols).toString();
    }

    /** A new card at the top of a column; returns its id, or 0 when the title is empty. */
    synchronized long addCard(long columnId, String title) {
        title = title == null ? "" : title.trim();
        if (title.isEmpty()) return 0;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long board;
            try (Cursor c = db.rawQuery("SELECT board_id FROM columns WHERE id=?", new String[]{"" + columnId})) {
                if (!c.moveToFirst()) return 0;
                board = c.getLong(0);
            }
            long now = System.currentTimeMillis();
            ContentValues v = new ContentValues();
            String role = role(db, columnId);
            v.put("board_id", board); v.put("column_id", columnId); v.put("rank", 0); v.put("title", title); v.put("created", now);
            Long st = Flow.started(null, role, now), dn = Flow.done(null, null, role, now);
            if (st != null) v.put("started", st);
            if (dn != null) v.put("done", dn);
            long id = db.insert("cards", null, v);
            List<Long> order = Ranks.place(columnIds(db, columnId, id), id, 0);
            writeOrder(db, order);
            event(db, id, now, "create", null, columnId, null, 0);
            db.setTransactionSuccessful();
            undoSnap = null; // an Undo that came before this card would be stale
            return id;
        } finally { db.endTransaction(); }
    }

    // ---- Phase 2 writes. Each one is a single transaction and keeps a snapshot of the board for Undo. ----

    private interface Body { boolean run(SQLiteDatabase db, long now) throws Exception; }
    private JSONObject undoSnap;

    /** Runs a write in one transaction; when it reports a change, the state before it becomes the one Undo restores. */
    private synchronized boolean mutate(Body body) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            JSONObject before = snapshot(db);
            if (!body.run(db, System.currentTimeMillis())) return false;
            db.setTransactionSuccessful();
            undoSnap = before;
            return true;
        } catch (Exception e) {
            return false;
        } finally { db.endTransaction(); }
    }

    private static String role(SQLiteDatabase db, long columnId) {
        try (Cursor c = db.rawQuery("SELECT role FROM columns WHERE id=? AND archived=0", new String[]{"" + columnId})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    private static Long longOrNull(Cursor c, int i) { return c.isNull(i) ? null : Long.valueOf(c.getLong(i)); }

    /** Moves a card to another column (index < 0 = the top) or to another place in its own column. */
    synchronized boolean moveCard(final long cardId, final long toCol, final int index) {
        return mutate((db, now) -> {
            long from; Long started, done;
            try (Cursor c = db.rawQuery("SELECT column_id, started, done FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                from = c.getLong(0); started = longOrNull(c, 1); done = longOrNull(c, 2);
            }
            String toRole = role(db, toCol), fromRole = role(db, from);
            if (toRole == null) return false;
            int oldIndex = columnIds(db, from, 0).indexOf(cardId);
            List<Long> dst = Ranks.place(columnIds(db, toCol, cardId), cardId, index < 0 ? 0 : index);
            int newIndex = dst.indexOf(cardId);
            if (from == toCol && newIndex == oldIndex) return false;
            if (from != toCol) writeOrder(db, columnIds(db, from, cardId));
            ContentValues v = new ContentValues();
            v.put("column_id", toCol);
            Long st = Flow.started(started, toRole, now), dn = Flow.done(done, fromRole, toRole, now);
            if (st == null) v.putNull("started"); else v.put("started", st);
            if (dn == null) v.putNull("done"); else v.put("done", dn);
            db.update("cards", v, "id=?", new String[]{"" + cardId});
            writeOrder(db, dst);
            event(db, cardId, now, "move", from, toCol, oldIndex, newIndex);
            return true;
        });
    }

    /** Moves a card up (negative) or down (positive) inside its column by that many places. */
    synchronized boolean shiftCard(final long cardId, final int delta) {
        return mutate((db, now) -> {
            long colId;
            try (Cursor c = db.rawQuery("SELECT column_id FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                colId = c.getLong(0);
            }
            List<Long> ids = columnIds(db, colId, 0);
            List<Long> moved = Ranks.shift(ids, cardId, delta);
            if (moved.equals(ids)) return false;
            writeOrder(db, moved);
            event(db, cardId, now, "rank", colId, colId, ids.indexOf(cardId), moved.indexOf(cardId));
            return true;
        });
    }

    synchronized boolean editCard(final long cardId, String title, String note) {
        final String t = Flow.clean(title, 200);
        if (t == null) return false;
        final String n = note == null ? "" : note.trim();
        return mutate((db, now) -> {
            String ot, on;
            try (Cursor c = db.rawQuery("SELECT title, note FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                ot = c.getString(0); on = c.getString(1);
            }
            if (ot.equals(t) && on.equals(n)) return false;
            ContentValues v = new ContentValues();
            v.put("title", t); v.put("note", n);
            db.update("cards", v, "id=?", new String[]{"" + cardId});
            event(db, cardId, now, "edit", null, null, null, null);
            return true;
        });
    }

    /** Soft delete: the card stays in the database with archived=1 and keeps its history. */
    synchronized boolean archiveCard(final long cardId) {
        return mutate((db, now) -> {
            long colId;
            try (Cursor c = db.rawQuery("SELECT column_id FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                colId = c.getLong(0);
            }
            int idx = columnIds(db, colId, 0).indexOf(cardId);
            db.execSQL("UPDATE cards SET archived=1 WHERE id=?", new Object[]{cardId});
            writeOrder(db, columnIds(db, colId, 0));
            event(db, cardId, now, "archive", colId, null, idx, null);
            return true;
        });
    }

    synchronized boolean renameColumn(final long columnId, String name) {
        final String n = Flow.clean(name, 40);
        if (n == null) return false;
        return mutate((db, now) -> {
            ContentValues v = new ContentValues();
            v.put("name", n);
            return db.update("columns", v, "id=? AND archived=0 AND name<>?", new String[]{"" + columnId, n}) > 0;
        });
    }

    synchronized boolean setColumnRole(final long columnId, final String role) {
        if (!Flow.validRole(role)) return false;
        return mutate((db, now) -> {
            ContentValues v = new ContentValues();
            v.put("role", role);
            return db.update("columns", v, "id=? AND archived=0 AND role<>?", new String[]{"" + columnId, role}) > 0;
        });
    }

    /** limit: a positive number, or empty / 0 for no limit. Advisory only. */
    synchronized boolean setWipLimit(final long columnId, String limit) {
        final Integer n = Flow.wipLimit(limit);
        return mutate((db, now) -> {
            Integer old = null;
            try (Cursor c = db.rawQuery("SELECT wip_limit FROM columns WHERE id=? AND archived=0", new String[]{"" + columnId})) {
                if (!c.moveToFirst()) return false;
                if (!c.isNull(0)) old = c.getInt(0);
            }
            if (n == null ? old == null : n.equals(old)) return false;
            ContentValues v = new ContentValues();
            if (n == null) v.putNull("wip_limit"); else v.put("wip_limit", n);
            db.update("columns", v, "id=?", new String[]{"" + columnId});
            return true;
        });
    }

    /** Moves a column left (negative) or right (positive) by that many places. */
    synchronized boolean moveColumn(final long columnId, final int delta) {
        return mutate((db, now) -> {
            List<Long> ids = new ArrayList<>();
            try (Cursor c = db.rawQuery("SELECT id FROM columns WHERE board_id=(SELECT board_id FROM columns WHERE id=?) AND archived=0 ORDER BY ord", new String[]{"" + columnId})) {
                while (c.moveToNext()) ids.add(c.getLong(0));
            }
            List<Long> out = Ranks.shift(ids, columnId, delta);
            if (out.equals(ids)) return false;
            for (int i = 0; i < out.size(); i++) db.execSQL("UPDATE columns SET ord=? WHERE id=?", new Object[]{i, out.get(i)});
            return true;
        });
    }

    /** A new custom column at the right end; returns its id or 0. */
    synchronized long addColumn(String name) {
        final String n = Flow.clean(name, 40);
        if (n == null) return 0;
        final long[] id = {0};
        mutate((db, now) -> {
            long board;
            try (Cursor c = db.rawQuery("SELECT id FROM boards ORDER BY ord, id LIMIT 1", null)) {
                if (!c.moveToFirst()) return false;
                board = c.getLong(0);
            }
            int ord = 0;
            try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(ord), -1) + 1 FROM columns WHERE board_id=?", new String[]{"" + board})) {
                if (c.moveToFirst()) ord = c.getInt(0);
            }
            ContentValues v = new ContentValues();
            v.put("board_id", board); v.put("name", n); v.put("role", "custom"); v.put("ord", ord);
            id[0] = db.insert("columns", null, v);
            return id[0] > 0;
        });
        return id[0];
    }

    /** Puts the board back to the state before the last write. Returns false when there is nothing to undo. */
    synchronized boolean undo() {
        if (undoSnap == null) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            JSONObject was = undoSnap, cur = snapshot(db);
            long now = System.currentTimeMillis();
            JSONArray cs = was.getJSONArray("cols");
            java.util.Set<Long> known = new java.util.HashSet<>();
            for (int i = 0; i < cs.length(); i++) {
                JSONObject o = cs.getJSONObject(i);
                known.add(o.getLong("id"));
                ContentValues v = new ContentValues();
                v.put("name", o.getString("name")); v.put("role", o.getString("role")); v.put("ord", o.getInt("ord")); v.put("archived", o.getInt("arch"));
                if (o.isNull("wip")) v.putNull("wip_limit"); else v.put("wip_limit", o.getInt("wip"));
                db.update("columns", v, "id=?", new String[]{"" + o.getLong("id")});
            }
            JSONArray nowCols = cur.getJSONArray("cols");
            for (int i = 0; i < nowCols.length(); i++) {
                long id = nowCols.getJSONObject(i).getLong("id");
                if (known.contains(id)) continue;
                // a column made after the snapshot: removed, or hidden if cards ever pointed at it
                db.execSQL("DELETE FROM columns WHERE id=? AND NOT EXISTS (SELECT 1 FROM cards WHERE column_id=?)", new Object[]{id, id});
                db.execSQL("UPDATE columns SET archived=1 WHERE id=?", new Object[]{id});
            }
            java.util.Map<Long, JSONObject> curCards = new java.util.HashMap<>();
            JSONArray cc = cur.getJSONArray("cards");
            for (int i = 0; i < cc.length(); i++) curCards.put(cc.getJSONObject(i).getLong("id"), cc.getJSONObject(i));
            JSONArray ks = was.getJSONArray("cards");
            for (int i = 0; i < ks.length(); i++) {
                JSONObject o = ks.getJSONObject(i);
                long id = o.getLong("id");
                JSONObject c2 = curCards.get(id);
                if (c2 != null && o.toString().equals(c2.toString())) continue;
                ContentValues v = new ContentValues();
                v.put("column_id", o.getLong("col")); v.put("rank", o.getInt("rank"));
                v.put("title", o.getString("title")); v.put("note", o.getString("note")); v.put("archived", o.getInt("arch"));
                if (o.isNull("started")) v.putNull("started"); else v.put("started", o.getLong("started"));
                if (o.isNull("done")) v.putNull("done"); else v.put("done", o.getLong("done"));
                db.update("cards", v, "id=?", new String[]{"" + id});
                event(db, id, now, "undo", c2 == null ? null : Long.valueOf(c2.getLong("col")), o.getLong("col"),
                        c2 == null ? null : Integer.valueOf(c2.getInt("rank")), o.getInt("rank"));
            }
            db.setTransactionSuccessful();
            undoSnap = null;
            return true;
        } catch (Exception e) {
            return false;
        } finally { db.endTransaction(); }
    }

    /** Every column and card as it is now (small: a personal board), so Undo can restore it exactly. */
    private static JSONObject snapshot(SQLiteDatabase db) throws Exception {
        JSONObject o = new JSONObject();
        JSONArray cols = new JSONArray(), cards = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT id, name, role, ord, wip_limit, archived FROM columns ORDER BY id", null)) {
            while (c.moveToNext()) {
                JSONObject j = new JSONObject().put("id", c.getLong(0)).put("name", c.getString(1)).put("role", c.getString(2)).put("ord", c.getInt(3)).put("arch", c.getInt(5));
                j.put("wip", c.isNull(4) ? JSONObject.NULL : (Object) Integer.valueOf(c.getInt(4)));
                cols.put(j);
            }
        }
        try (Cursor c = db.rawQuery("SELECT id, column_id, rank, title, note, started, done, archived FROM cards ORDER BY id", null)) {
            while (c.moveToNext()) {
                JSONObject j = new JSONObject().put("id", c.getLong(0)).put("col", c.getLong(1)).put("rank", c.getInt(2)).put("title", c.getString(3)).put("note", c.getString(4)).put("arch", c.getInt(7));
                j.put("started", c.isNull(5) ? JSONObject.NULL : (Object) Long.valueOf(c.getLong(5)));
                j.put("done", c.isNull(6) ? JSONObject.NULL : (Object) Long.valueOf(c.getLong(6)));
                cards.put(j);
            }
        }
        return o.put("cols", cols).put("cards", cards);
    }

    private static List<Long> columnIds(SQLiteDatabase db, long columnId, long except) {
        List<Long> ids = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id FROM cards WHERE column_id=? AND archived=0 AND id<>? ORDER BY rank", new String[]{"" + columnId, "" + except})) {
            while (c.moveToNext()) ids.add(c.getLong(0));
        }
        return ids;
    }

    private static void writeOrder(SQLiteDatabase db, List<Long> ids) {
        for (int i = 0; i < ids.size(); i++) db.execSQL("UPDATE cards SET rank=? WHERE id=?", new Object[]{i, ids.get(i)});
    }

    static void event(SQLiteDatabase db, long card, long at, String type, Long fromCol, Long toCol, Integer fromRank, Integer toRank) {
        ContentValues v = new ContentValues();
        v.put("card_id", card); v.put("at", at); v.put("type", type);
        if (fromCol != null) v.put("from_col", fromCol);
        if (toCol != null) v.put("to_col", toCol);
        if (fromRank != null) v.put("from_rank", fromRank);
        if (toRank != null) v.put("to_rank", toRank);
        db.insert("card_events", null, v);
    }
}
