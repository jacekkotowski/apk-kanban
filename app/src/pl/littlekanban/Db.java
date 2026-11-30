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
            v.put("board_id", board); v.put("column_id", columnId); v.put("rank", 0); v.put("title", title); v.put("created", now);
            long id = db.insert("cards", null, v);
            List<Long> order = Ranks.place(columnIds(db, columnId, id), id, 0);
            writeOrder(db, order);
            event(db, id, now, "create", null, columnId, null, 0);
            db.setTransactionSuccessful();
            return id;
        } finally { db.endTransaction(); }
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
