package pl.littlekanban;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.SystemClock;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The board in SQLite. Schema version 1 is the first one; later versions only add (see PLAN.md, data model).
 * Every change of a card writes a row to card_events, so statistics can be computed from history later.
 */
final class Db extends SQLiteOpenHelper {
    static final int VERSION = 6;
    private static Db one;
    private final Context ctx;

    static synchronized Db get(Context c) {
        if (one == null) one = new Db(c.getApplicationContext());
        return one;
    }

    private Db(Context c) { super(c, "kanban.db", null, VERSION); ctx = c; }

    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE boards(id INTEGER PRIMARY KEY, name TEXT NOT NULL, ord INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)");
        // role: backlog, active, blocked, done or custom. Behaviour and statistics read the role, never the name.
        db.execSQL("CREATE TABLE columns(id INTEGER PRIMARY KEY, board_id INTEGER NOT NULL REFERENCES boards(id), name TEXT NOT NULL, role TEXT NOT NULL DEFAULT 'custom', ord INTEGER NOT NULL, wip_limit INTEGER, archived INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE families(id INTEGER PRIMARY KEY, name TEXT, colour INTEGER NOT NULL, created INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE cards(id INTEGER PRIMARY KEY, board_id INTEGER NOT NULL REFERENCES boards(id), column_id INTEGER NOT NULL REFERENCES columns(id), rank INTEGER NOT NULL,"
                + " parent_id INTEGER REFERENCES cards(id), family_id INTEGER REFERENCES families(id), title TEXT NOT NULL, note TEXT NOT NULL DEFAULT '',"
                + " created INTEGER NOT NULL, started INTEGER, done INTEGER, archived INTEGER NOT NULL DEFAULT 0, next_step TEXT, due TEXT)"); // next_step is the v3 column: NULL = never asked, empty = skipped
        db.execSQL("CREATE INDEX cards_col ON cards(column_id, rank)");
        db.execSQL("CREATE TABLE card_events(id INTEGER PRIMARY KEY, card_id INTEGER NOT NULL REFERENCES cards(id), at INTEGER NOT NULL, type TEXT NOT NULL,"
                + " from_col INTEGER, to_col INTEGER, from_rank INTEGER, to_rank INTEGER, info TEXT)");
        db.execSQL("CREATE INDEX events_card ON card_events(card_id, at)");
        // status: active, paused, done, stopped, uncertain. At most one row may be active or paused (index below).
        db.execSQL("CREATE TABLE work_sessions(id INTEGER PRIMARY KEY, card_id INTEGER NOT NULL REFERENCES cards(id), mode TEXT NOT NULL, planned_s INTEGER,"
                + " started_wall INTEGER NOT NULL, run_since_wall INTEGER, active_s INTEGER NOT NULL DEFAULT 0, ended_wall INTEGER, status TEXT NOT NULL, note TEXT,"
                + " run_wall INTEGER, run_elapsed INTEGER, boot_count INTEGER, last_seen_wall INTEGER, memo TEXT)"); // run_wall to last_seen_wall are the v2 columns, memo the v4 column (onUpgrade adds them with ALTER)
        db.execSQL("CREATE UNIQUE INDEX one_open_session ON work_sessions((1)) WHERE status IN ('active','paused')");
        db.execSQL(WORK_INTERVALS);
        db.execSQL("CREATE TABLE session_corrections(id INTEGER PRIMARY KEY, session_id INTEGER NOT NULL REFERENCES work_sessions(id), at INTEGER NOT NULL,"
                + " old_active_s INTEGER NOT NULL, new_active_s INTEGER NOT NULL, reason TEXT)");
        db.execSQL("CREATE TABLE prefs(k TEXT PRIMARY KEY, v TEXT)");
        db.execSQL(VOICE_NOTES); db.execSQL(VOICE_INDEX);
        long now = System.currentTimeMillis();
        ContentValues b = new ContentValues();
        b.put("name", "My board"); b.put("created", now);
        long board = db.insert("boards", null, b);
        String[][] cols = {{"Later", "backlog"}, {"Doing", "active"}, {"Waiting", "blocked"}, {"Finished", "done"}};
        for (int i = 0; i < cols.length; i++) {
            ContentValues c = new ContentValues();
            c.put("board_id", board); c.put("name", cols[i][0]); c.put("role", cols[i][1]); c.put("ord", i);
            if ("active".equals(cols[i][1])) c.put("wip_limit", 3);
            db.insert("columns", null, c);
        }
    }

    /** One row per running stretch of a session, closed on pause, stop or finish. end_wall = start_wall + secs * 1000. */
    private static final String WORK_INTERVALS = "CREATE TABLE work_intervals(id INTEGER PRIMARY KEY, session_id INTEGER NOT NULL REFERENCES work_sessions(id),"
            + " start_wall INTEGER NOT NULL, end_wall INTEGER NOT NULL, secs INTEGER NOT NULL)";

    /** v5 (PLAN.md section 15): voice notes. audio is the DRED stream as base64 text (VoiceNote), so the backup carries it; ms is the recorded length. */
    private static final String VOICE_NOTES = "CREATE TABLE voice_notes(id INTEGER PRIMARY KEY, card_id INTEGER NOT NULL REFERENCES cards(id), created INTEGER NOT NULL,"
            + " ms INTEGER NOT NULL, text TEXT, audio TEXT NOT NULL)";
    private static final String VOICE_INDEX = "CREATE INDEX voice_card ON voice_notes(card_id, created)";

    /** Additive migrations, one block per version: only ALTER TABLE ADD COLUMN and CREATE, never a rewrite of existing rows. */
    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if (from < 2) {
            // v2: the focus timer (PLAN.md section 5). No session was ever written by v1 builds, so no data needs converting.
            db.execSQL("ALTER TABLE work_sessions ADD COLUMN run_wall INTEGER");
            db.execSQL("ALTER TABLE work_sessions ADD COLUMN run_elapsed INTEGER");
            db.execSQL("ALTER TABLE work_sessions ADD COLUMN boot_count INTEGER");
            db.execSQL("ALTER TABLE work_sessions ADD COLUMN last_seen_wall INTEGER");
            db.execSQL(WORK_INTERVALS);
        }
        if (from < 3) {
            // v3: the calm "Doing" design (PLAN.md section 5b): a first step on each card, and the four old default column names get their new words.
            // A column is renamed only when its name is exactly an old default; a name the user changed is never touched (Calm.renamed).
            db.execSQL("ALTER TABLE cards ADD COLUMN next_step TEXT");
            java.util.Map<Long, String> rename = new java.util.HashMap<>();
            try (Cursor c = db.rawQuery("SELECT id, name FROM columns", null)) {
                while (c.moveToNext()) { String n = Calm.renamed(c.getString(1)); if (n != null) rename.put(c.getLong(0), n); }
            }
            for (java.util.Map.Entry<Long, String> e : rename.entrySet()) db.execSQL("UPDATE columns SET name=? WHERE id=?", new Object[]{e.getValue(), e.getKey()});
        }
        if (from < 4) {
            // v4: the optional "What did you do?" of a session (PLAN.md section 11.2). Nothing else changes; every session is kept as it is.
            db.execSQL("ALTER TABLE work_sessions ADD COLUMN memo TEXT");
        }
        if (from < 5) {
            // v5: voice notes (PLAN.md section 15). A new table; nothing else changes.
            db.execSQL(VOICE_NOTES); db.execSQL(VOICE_INDEX);
        }
        if (from < 6) {
            // v6: the deadline (PLAN.md section 17), a day as "2026-12-26"; NULL = none.
            db.execSQL("ALTER TABLE cards ADD COLUMN due TEXT");
        }
    }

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
        long wall = System.currentTimeMillis();
        List<Family.Node> nodes = nodes(db);
        java.util.Map<Long, Long> focus = new java.util.HashMap<>(); // seconds of focus per card (sessions the user has not settled are left out), for the large density
        try (Cursor c = db.rawQuery("SELECT s.card_id, SUM(i.end_wall - i.start_wall) / 1000 FROM work_intervals i JOIN work_sessions s ON s.id=i.session_id WHERE s.status<>'uncertain' GROUP BY s.card_id", null)) {
            while (c.moveToNext()) focus.put(c.getLong(0), c.getLong(1));
        }
        java.util.Map<Long, long[]> own = new java.util.HashMap<>(); // per card: {counted sessions, seconds of the ended ones} (Calm.counts)
        java.util.Map<Long, String> logLine = new java.util.HashMap<>(); // per card: its newest log line (ended, not uncertain)
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        try (Cursor c = db.rawQuery("SELECT card_id, status, active_s, started_wall, memo FROM work_sessions ORDER BY started_wall, id", null)) {
            while (c.moveToNext()) {
                long card = c.getLong(0); String st = c.getString(1);
                if (!Calm.counts(st)) continue;
                long[] o = own.get(card);
                if (o == null) { o = new long[2]; own.put(card, o); }
                o[0]++;
                if (SessionLog.shows(st)) { o[1] += c.getLong(2); logLine.put(card, SessionLog.line(c.getLong(3), c.getLong(2), c.isNull(4) ? null : c.getString(4), tz)); }
            }
        }
        java.time.LocalDate today = java.time.LocalDate.now();
        JSONArray cols = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT id, name, role, wip_limit FROM columns WHERE board_id=? AND archived=0 ORDER BY ord", new String[]{"" + board})) {
            while (c.moveToNext()) {
                JSONObject col = new JSONObject().put("id", c.getLong(0)).put("name", c.getString(1)).put("role", c.getString(2));
                if (!c.isNull(3)) col.put("wip", c.getInt(3));
                JSONArray cards = new JSONArray();
                try (Cursor k = db.rawQuery("SELECT id, title, note, parent_id, family_id, next_step, COALESCE((SELECT MAX(at) FROM card_events WHERE card_id=cards.id), created), (SELECT info FROM card_events e WHERE e.card_id=cards.id AND e.type='move' AND e.to_col=cards.column_id ORDER BY e.id DESC LIMIT 1), due FROM cards WHERE column_id=? AND archived=0 ORDER BY rank", new String[]{"" + c.getLong(0)})) {
                    while (k.moveToNext()) {
                        JSONObject card = new JSONObject().put("id", k.getLong(0)).put("title", k.getString(1)).put("note", k.getString(2));
                        if (!k.isNull(3)) card.put("parent", k.getLong(3));
                        if (!k.isNull(4)) card.put("family", k.getLong(4));
                        Long fs = focus.get(k.getLong(0));
                        if (fs != null && fs > 0) card.put("focusS", fs);
                        long[] sn = Calm.sessionSums(nodes, own, k.getLong(0));
                        if (sn[0] > 0) card.put("sessN", sn[0]).put("sessS", sn[1]); // a parent: its own sessions and those of its steps
                        if (logLine.containsKey(k.getLong(0))) card.put("logLine", logLine.get(k.getLong(0)));
                        if (!k.isNull(5)) card.put("next", k.getString(5)); // absent = never asked, empty = skipped
                        String due = "done".equals(col.getString("role")) || k.isNull(8) ? null : Due.valid(k.getString(8));
                        if (due != null) card.put("due", due).put("dueIn", Due.days(due, today)).put("dueText", Due.label(due, today));
                        if (Calm.someday(col.getString("role"), k.getLong(6), wall)) card.put("someday", true);
                        if ("blocked".equals(col.getString("role")) && !k.isNull(7) && !k.getString(7).isEmpty()) card.put("waiting", k.getString(7)); // what the card waits on
                        int[] pr = Family.progress(nodes, k.getLong(0));
                        if (pr[1] > 0) { // a parent: finished leaves, all leaves, and its first step that is not finished (the action it shows as "Next step")
                            card.put("prog", new JSONArray().put(pr[0]).put(pr[1]));
                            long nl = Family.firstOpenLeaf(nodes, k.getLong(0));
                            if (nl > 0) card.put("nextLeaf", new JSONObject().put("id", nl).put("title", cardTitle(db, nl)));
                        }
                        cards.put(card);
                    }
                }
                col.put("cards", cards);
                cols.put(col);
            }
        }
        out.put("today", todayJson(db, wall));
        JSONArray fams = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT id, name, colour FROM families ORDER BY id", null)) {
            while (c.moveToNext()) {
                int ci = Math.max(0, Math.min(c.getInt(2), Family.LIGHT.length - 1));
                String nm = c.isNull(1) ? "" : c.getString(1);
                fams.put(new JSONObject().put("id", c.getLong(0)).put("name", nm).put("letter", Family.initial(nm)).put("colour", ci)
                        .put("colourName", Family.NAMES[ci]).put("light", Family.LIGHT[ci]).put("dark", Family.DARK[ci]));
            }
        }
        out.put("families", fams);
        return out.put("columns", cols).toString();
    }

    /** Every card that is not archived as the rules of splitting see it: its parent, and whether it sits in a column with the role done. */
    private static List<Family.Node> nodes(SQLiteDatabase db) {
        List<Family.Node> out = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT k.id, k.parent_id, o.role FROM cards k JOIN columns o ON o.id=k.column_id WHERE k.archived=0 ORDER BY k.id", null)) {
            while (c.moveToNext()) out.add(new Family.Node(c.getLong(0), c.isNull(1) ? null : Long.valueOf(c.getLong(1)), "done".equals(c.getString(2))));
        }
        return out;
    }

    /** "Today" in the phone's time zone: cards finished since local midnight (a card with steps is not an action, so it is not counted), and focus seconds of work intervals clipped to today. Uncertain sessions are not counted until the user settles them. */
    private static JSONObject todayJson(SQLiteDatabase db, long wall) throws Exception {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long from = Calm.dayStart(wall, tz), to = Calm.dayEnd(wall, tz), secs = 0;
        int finished = 0;
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM cards WHERE done>=? AND done<? AND NOT EXISTS (SELECT 1 FROM cards ch WHERE ch.parent_id=cards.id AND ch.archived=0)", new String[]{"" + from, "" + to})) {
            if (c.moveToFirst()) finished = c.getInt(0);
        }
        try (Cursor c = db.rawQuery("SELECT i.start_wall, i.end_wall FROM work_intervals i JOIN work_sessions s ON s.id=i.session_id"
                + " WHERE s.status<>'uncertain' AND i.end_wall>? AND i.start_wall<?", new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) secs += Timer.clipMs(c.getLong(0), c.getLong(1), from, to) / 1000;
        }
        int sessions = 0; // sessions that began today and count (ended and not uncertain, or running)
        try (Cursor c = db.rawQuery("SELECT status FROM work_sessions WHERE started_wall>=? AND started_wall<?", new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) if (Calm.counts(c.getString(0))) sessions++;
        }
        return new JSONObject().put("finished", finished).put("focusSecs", secs).put("sessions", sessions);
    }

    /** A new card at the top of a column; returns its id, or 0 when the title is empty. */
    synchronized long addCard(long columnId, String title) { return addCard(columnId, title, ""); }

    /** A new card at the top of the first column with the role backlog (Later); 0 when the title is empty or there is no such column. */
    synchronized long addToLater(String title, String note) {
        long col = 0;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM columns WHERE role='backlog' AND archived=0 ORDER BY board_id, ord LIMIT 1", null)) {
            if (c.moveToFirst()) col = c.getLong(0);
        }
        return col == 0 ? 0 : addCard(col, title, note);
    }

    /**
     * A voice note as a new card at the top of Later (PLAN.md 15): the card, its sound and a "voice" event in one transaction.
     * Returns the card id, or 0 when there is no Later column.
     */
    synchronized long addVoiceToLater(String title, String note, long ms, String text, byte[] dred) {
        long col = 0;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM columns WHERE role='backlog' AND archived=0 ORDER BY board_id, ord LIMIT 1", null)) {
            if (c.moveToFirst()) col = c.getLong(0);
        }
        if (col == 0) return 0;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction(); // addCardRaw's own transaction nests inside this one
        long id;
        try {
            id = addCardRaw(col, title, note);
            if (id <= 0) return 0;
            insertVoice(db, id, ms, text, dred, System.currentTimeMillis());
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        changed();
        return id;
    }

    /** The sound of a voice note and its "voice" event; inside the caller's transaction. */
    private static void insertVoice(SQLiteDatabase db, long card, long ms, String text, byte[] dred, long created) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("card_id", card); v.put("created", created); v.put("ms", ms); v.put("audio", VoiceNote.toText(dred));
        if (text != null && !text.isEmpty()) v.put("text", text);
        long vid = db.insertOrThrow("voice_notes", null, v);
        event(db, card, now, "voice", null, null, null, null, "" + vid);
    }

    /** A voice note on a card that exists (PLAN.md 16): its words go to the end of the card's note, its sound is kept beside it. False when the card is gone. */
    synchronized boolean addVoiceToCard(long card, long ms, String text, byte[] dred) { return addVoiceToCard(card, ms, text, dred, System.currentTimeMillis()); }
    /** created: when it began, for a part of a long note (it is the time in the heading over its words). */
    synchronized boolean addVoiceToCard(long card, long ms, String text, byte[] dred, long created) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String note;
            try (Cursor c = db.rawQuery("SELECT note FROM cards WHERE id=? AND archived=0", new String[]{"" + card})) {
                if (!c.moveToFirst()) return false;
                note = c.getString(0);
            }
            if (text != null && !text.trim().isEmpty()) {
                ContentValues v = new ContentValues();
                v.put("note", VoiceNote.addWords(note, text));
                db.update("cards", v, "id=?", new String[]{"" + card});
            }
            insertVoice(db, card, ms, text, dred, created);
            db.setTransactionSuccessful();
            undoSnap = null;
        } finally { db.endTransaction(); }
        changed();
        return true;
    }

    /** Words of a long note at the end of a card's note (VoiceNote.piece), with an "edit" event. False when the card is gone. */
    synchronized boolean growNote(long card, String piece) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            try (Cursor c = db.rawQuery("SELECT note FROM cards WHERE id=? AND archived=0", new String[]{"" + card})) {
                if (!c.moveToFirst()) return false;
                v.put("note", VoiceNote.grow(c.getString(0), piece));
            }
            db.update("cards", v, "id=?", new String[]{"" + card});
            event(db, card, System.currentTimeMillis(), "edit", null, null, null, null);
            db.setTransactionSuccessful();
            undoSnap = null;
        } finally { db.endTransaction(); }
        changed();
        return true;
    }

    /** The voice notes of a card, oldest first: [{"id","ms","created"}]. */
    synchronized String voiceNotesJson(long card) throws Exception {
        JSONArray a = new JSONArray();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id, ms, created FROM voice_notes WHERE card_id=? ORDER BY created, id", new String[]{"" + card})) {
            while (c.moveToNext()) a.put(new JSONObject().put("id", c.getLong(0)).put("ms", c.getLong(1)).put("created", c.getLong(2)));
        }
        return a.toString();
    }

    /** The DRED stream of one voice note, or null. */
    synchronized byte[] voiceAudio(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT audio FROM voice_notes WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? VoiceNote.fromText(c.getString(0)) : null;
        }
    }

    /** Deletes one voice note, with a "voice_deleted" event on its card. */
    synchronized boolean deleteVoiceNote(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long card;
            try (Cursor c = db.rawQuery("SELECT card_id FROM voice_notes WHERE id=?", new String[]{"" + id})) {
                if (!c.moveToFirst()) return false;
                card = c.getLong(0);
            }
            db.delete("voice_notes", "id=?", new String[]{"" + id});
            event(db, card, System.currentTimeMillis(), "voice_deleted", null, null, null, null, "" + id);
            db.setTransactionSuccessful();
            undoSnap = null;
        } finally { db.endTransaction(); }
        changed();
        return true;
    }

    /** Same, with a note. */
    synchronized long addCard(long columnId, String title, String note) {
        long id = addCardRaw(columnId, title, note);
        if (id > 0) changed();
        return id;
    }

    private long addCardRaw(long columnId, String title, String note) {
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
            if (note != null && !note.trim().isEmpty()) v.put("note", note.trim());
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
        boolean ok = false;
        db.beginTransaction();
        try {
            JSONObject before = snapshot(db);
            if (!body.run(db, System.currentTimeMillis())) return false;
            db.setTransactionSuccessful();
            undoSnap = before;
            ok = true;
            return true;
        } catch (Exception e) {
            return false;
        } finally { db.endTransaction(); if (ok) changed(); }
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

    /** next: the first step, trimmed and cut to 200; null leaves it as it is, empty records that it was skipped. */
    synchronized boolean editCard(final long cardId, String title, String note, String next) {
        final String t = Flow.clean(title, 200);
        if (t == null) return false;
        final String n = note == null ? "" : note.trim();
        final String x = next == null ? null : (next.trim().length() > 200 ? next.trim().substring(0, 200) : next.trim());
        return mutate((db, now) -> {
            String ot, on, ox;
            try (Cursor c = db.rawQuery("SELECT title, note, next_step FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                ot = c.getString(0); on = c.getString(1); ox = c.isNull(2) ? null : c.getString(2);
            }
            if (ot.equals(t) && on.equals(n) && (x == null || x.equals(ox))) return false;
            ContentValues v = new ContentValues();
            v.put("title", t); v.put("note", n);
            if (x != null) v.put("next_step", x);
            db.update("cards", v, "id=?", new String[]{"" + cardId});
            event(db, cardId, now, "edit", null, null, null, null);
            return true;
        });
    }

    /** Sets a card's deadline (an ISO day) or takes it away (null or empty), with a "due" event that keeps the day. */
    synchronized boolean setDue(final long cardId, final String day) {
        final String d = Due.valid(day);
        if (d == null && day != null && !day.isEmpty()) return false; // not a day: nothing is changed
        return mutate((db, now) -> {
            String was;
            try (Cursor c = db.rawQuery("SELECT due FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                was = c.isNull(0) ? null : c.getString(0);
            }
            if (d == null ? was == null : d.equals(was)) return false;
            ContentValues v = new ContentValues();
            if (d == null) v.putNull("due"); else v.put("due", d);
            db.update("cards", v, "id=?", new String[]{"" + cardId});
            event(db, cardId, now, "due", null, null, null, null, d == null ? "" : d);
            return true;
        });
    }

    /**
     * Soft delete: the card stays in the database with archived=1 and keeps its history. A card with steps never leaves orphans:
     * withSteps archives every step below it too, otherwise the steps are detached (no parent) and keep their family.
     */
    synchronized boolean archiveCard(final long cardId, final boolean withSteps) {
        return mutate((db, now) -> {
            try (Cursor c = db.rawQuery("SELECT 1 FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
            }
            List<Long> gone = new ArrayList<>();
            gone.add(cardId);
            if (withSteps) gone.addAll(Family.descendants(nodes(db), cardId));
            else {
                List<Long> kids = new ArrayList<>();
                try (Cursor c = db.rawQuery("SELECT id FROM cards WHERE parent_id=? AND archived=0", new String[]{"" + cardId})) {
                    while (c.moveToNext()) kids.add(c.getLong(0));
                }
                for (long k : kids) {
                    db.execSQL("UPDATE cards SET parent_id=NULL WHERE id=?", new Object[]{k});
                    event(db, k, now, "detach", null, null, null, null, "The card with these steps was archived");
                }
            }
            java.util.Set<Long> cols = new java.util.LinkedHashSet<>();
            for (long id : gone) {
                long colId;
                try (Cursor c = db.rawQuery("SELECT column_id FROM cards WHERE id=?", new String[]{"" + id})) {
                    if (!c.moveToFirst()) continue;
                    colId = c.getLong(0);
                }
                int idx = columnIds(db, colId, 0).indexOf(id);
                db.execSQL("UPDATE cards SET archived=1 WHERE id=?", new Object[]{id});
                cols.add(colId);
                event(db, id, now, "archive", colId, null, idx, null);
            }
            for (long colId : cols) writeOrder(db, columnIds(db, colId, 0));
            return true;
        });
    }

    /** How many finished cards Save and clear would take (Clear.pick): {"week": finished more than a week ago, "all": every one}. */
    synchronized String toClear() throws Exception {
        Stats.Input in = input(getReadableDatabase());
        return new JSONObject().put("week", Clear.pick(in, Clear.weekAgo(in.now, in.tz)).size()).put("all", Clear.pick(in, Long.MAX_VALUE).size()).toString();
    }

    /** Writes the finished cards to one Markdown file (save: name, text; true once it is really there) and only then archives them, all or none, as one change for Undo. Returns how many; 0 = nothing changed. */
    synchronized int clearFinished(final boolean all, final String appVersion, final java.util.function.BiPredicate<String, String> save) {
        final int[] n = {0};
        boolean ok = mutate((db, now) -> {
            Stats.Input in = input(db);
            List<Long> ids = Clear.pick(in, all ? Long.MAX_VALUE : Clear.weekAgo(in.now, in.tz));
            if (ids.isEmpty() || !save.test(Clear.fileName(in.now, in.tz), Clear.markdown(in, ids, appVersion))) return false;
            java.util.Set<Long> cols = new java.util.LinkedHashSet<>();
            for (Stats.Card c : in.cards) if (ids.contains(c.id)) {
                db.execSQL("UPDATE cards SET archived=1 WHERE id=?", new Object[]{c.id});
                event(db, c.id, now, "archive", c.col, null, c.rank, null);
                cols.add(c.col);
            }
            for (long colId : cols) writeOrder(db, columnIds(db, colId, 0));
            n[0] = ids.size();
            return true;
        });
        return ok ? n[0] : 0;
    }

    /** Saves what a card in Waiting is waiting on, as the info of the move that put it there. False when the card is not in a blocked column or the text is empty. */
    synchronized boolean setImpediment(final long cardId, String text) {
        final String s = Flow.clean(text, 200);
        if (s == null) return false;
        return tx((db, wall, el, boot) -> {
            long col;
            try (Cursor c = db.rawQuery("SELECT column_id FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                col = c.getLong(0);
            }
            if (!"blocked".equals(role(db, col))) return false;
            long ev = -1;
            try (Cursor c = db.rawQuery("SELECT id FROM card_events WHERE card_id=? AND type='move' AND to_col=? ORDER BY id DESC LIMIT 1", new String[]{"" + cardId, "" + col})) {
                if (c.moveToFirst()) ev = c.getLong(0);
            }
            if (ev < 0) return false;
            db.execSQL("UPDATE card_events SET info=? WHERE id=?", new Object[]{s, ev});
            return true;
        });
    }

    /**
     * Splits a card into steps: each non-empty title becomes a child card (parent = this card, the same family) at the top of Later, in the order given.
     * A card without a family gets a new one named after the top card of its chain, with the next colour of the palette. The card itself stays where it is.
     * Returns the number of steps made. Not undoable: Undo restores cards that existed, and (as for a new card) the steps are new.
     */
    synchronized int splitCard(final long cardId, List<String> titles) {
        final List<String> t = new ArrayList<>();
        if (titles != null) for (String x : titles) { String c = Flow.clean(x, 200); if (c != null) t.add(c); if (t.size() >= 30) break; }
        if (t.isEmpty()) return 0;
        final int[] made = {0};
        mutate((db, now) -> {
            long board, col; Long fam; String title;
            try (Cursor c = db.rawQuery("SELECT board_id, column_id, family_id, title FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
                board = c.getLong(0); col = c.getLong(1); fam = longOrNull(c, 2); title = c.getString(3);
            }
            long root = Family.root(nodes(db), cardId);
            if (fam == null && root != cardId) {
                try (Cursor c = db.rawQuery("SELECT family_id, title FROM cards WHERE id=?", new String[]{"" + root})) {
                    if (c.moveToFirst()) { fam = longOrNull(c, 0); title = c.getString(1); }
                }
            }
            if (fam == null) { // a new family: named after the top card, the next colour in creation order
                List<Integer> used = new ArrayList<>();
                try (Cursor c = db.rawQuery("SELECT colour FROM families", null)) { while (c.moveToNext()) used.add(c.getInt(0)); }
                int[] u = new int[used.size()];
                for (int i = 0; i < u.length; i++) u[i] = used.get(i);
                ContentValues fv = new ContentValues();
                fv.put("name", title); fv.put("colour", Family.nextColour(u)); fv.put("created", now);
                fam = db.insert("families", null, fv);
                db.execSQL("UPDATE cards SET family_id=? WHERE id=?", new Object[]{fam, cardId});
                if (root != cardId) db.execSQL("UPDATE cards SET family_id=? WHERE id=?", new Object[]{fam, root});
            } else {
                db.execSQL("UPDATE cards SET family_id=? WHERE id=? AND family_id IS NULL", new Object[]{fam, cardId});
            }
            long later = col;
            try (Cursor c = db.rawQuery("SELECT id FROM columns WHERE board_id=? AND role='backlog' AND archived=0 ORDER BY ord LIMIT 1", new String[]{"" + board})) {
                if (c.moveToFirst()) later = c.getLong(0);
            }
            String lrole = role(db, later);
            List<Long> order = columnIds(db, later, 0);
            for (int i = 0; i < t.size(); i++) {
                ContentValues v = new ContentValues();
                v.put("board_id", board); v.put("column_id", later); v.put("rank", 0); v.put("title", t.get(i)); v.put("created", now);
                v.put("parent_id", cardId); v.put("family_id", fam);
                Long st = Flow.started(null, lrole, now), dn = Flow.done(null, null, lrole, now);
                if (st != null) v.put("started", st);
                if (dn != null) v.put("done", dn);
                long id = db.insert("cards", null, v);
                order = Ranks.place(order, id, i);
                event(db, id, now, "create", null, later, null, i, "Step of #" + cardId);
                made[0]++;
            }
            writeOrder(db, order);
            event(db, cardId, now, "split", null, null, null, null, made[0] + " steps");
            return true;
        });
        undoSnap = null;
        return made[0];
    }

    /** After a card was finished: the id of the parent whose steps are now all finished (and which is not finished itself), or 0. */
    synchronized long parentToFinish(long cardId) {
        long p = Family.parentToFinish(nodes(getReadableDatabase()), cardId);
        return p < 0 ? 0 : p;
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
        boolean ok = false;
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
                if (o.isNull("next")) v.putNull("next_step"); else v.put("next_step", o.getString("next"));
                if (o.isNull("due")) v.putNull("due"); else v.put("due", o.getString("due"));
                if (o.isNull("parent")) v.putNull("parent_id"); else v.put("parent_id", o.getLong("parent"));
                db.update("cards", v, "id=?", new String[]{"" + id});
                event(db, id, now, "undo", c2 == null ? null : Long.valueOf(c2.getLong("col")), o.getLong("col"),
                        c2 == null ? null : Integer.valueOf(c2.getInt("rank")), o.getInt("rank"));
            }
            db.setTransactionSuccessful();
            undoSnap = null;
            ok = true;
            return true;
        } catch (Exception e) {
            return false;
        } finally { db.endTransaction(); if (ok) changed(); }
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
        try (Cursor c = db.rawQuery("SELECT id, column_id, rank, title, note, started, done, archived, next_step, parent_id, due FROM cards ORDER BY id", null)) {
            while (c.moveToNext()) {
                JSONObject j = new JSONObject().put("id", c.getLong(0)).put("col", c.getLong(1)).put("rank", c.getInt(2)).put("title", c.getString(3)).put("note", c.getString(4)).put("arch", c.getInt(7));
                j.put("started", c.isNull(5) ? JSONObject.NULL : (Object) Long.valueOf(c.getLong(5)));
                j.put("done", c.isNull(6) ? JSONObject.NULL : (Object) Long.valueOf(c.getLong(6)));
                j.put("next", c.isNull(8) ? JSONObject.NULL : (Object) c.getString(8));
                j.put("due", c.isNull(10) ? JSONObject.NULL : (Object) c.getString(10));
                j.put("parent", c.isNull(9) ? JSONObject.NULL : (Object) Long.valueOf(c.getLong(9)));
                cards.put(j);
            }
        }
        return o.put("cols", cols).put("cards", cards);
    }

    /** The home-screen widget is painted again after every change it shows (board writes, session start, pause, resume, stop, the length, a restore). No-op when no widget is placed. */
    private void changed() { NextWidget.refresh(ctx); }

    /** The cards of the first board's Doing column (role active), in order, as the widget shows them. A parent with an unfinished step carries that step's title. */
    synchronized List<WidgetModel.Card> doingCards() {
        SQLiteDatabase db = getReadableDatabase();
        List<WidgetModel.Card> out = new ArrayList<>();
        long col = -1;
        try (Cursor c = db.rawQuery("SELECT c.id FROM columns c WHERE c.role='active' AND c.archived=0 AND c.board_id=(SELECT id FROM boards ORDER BY ord, id LIMIT 1) ORDER BY c.ord LIMIT 1", null)) {
            if (c.moveToFirst()) col = c.getLong(0);
        }
        if (col < 0) return out;
        List<Family.Node> nodes = nodes(db);
        try (Cursor k = db.rawQuery("SELECT id, title, next_step FROM cards WHERE column_id=? AND archived=0 ORDER BY rank", new String[]{"" + col})) {
            while (k.moveToNext()) {
                long id = k.getLong(0), nl = Family.progress(nodes, id)[1] > 0 ? Family.firstOpenLeaf(nodes, id) : -1;
                out.add(new WidgetModel.Card(id, k.getString(1), k.isNull(2) ? null : k.getString(2), nl > 0 ? cardTitle(db, nl) : null));
            }
        }
        return out;
    }

    /** The open session as the widget shows it (live seconds), or null. */
    synchronized WidgetModel.Open widgetOpen() {
        SQLiteDatabase db = getReadableDatabase();
        Open o = openSession(db);
        if (o == null) return null;
        long live = Timer.liveSecs(o.s, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount());
        return new WidgetModel.Open(o.id, o.cardId, cardTitle(db, o.cardId), o.s.countdown, o.s.plannedS, live, "active".equals(o.s.status));
    }

    // ---- Phase 3: focus sessions. The rules are in Timer.java; this part only stores them. Each write is one transaction
    // and none of them touches the board's Undo snapshot (a session is not a board change). ----

    /** A countdown that just reached its target, for the notification. */
    static final class Done {
        final long sessionId, cardId, activeS; final String title;
        Done(long sessionId, long cardId, long activeS, String title) { this.sessionId = sessionId; this.cardId = cardId; this.activeS = activeS; this.title = title; }
    }

    private static final class Open { long id, cardId; Timer.S s; }

    private interface SBody { boolean run(SQLiteDatabase db, long wall, long elapsed, long boot) throws Exception; }

    private int bootCount() {
        try { return Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.BOOT_COUNT, 0); } catch (Exception e) { return 0; }
    }

    private synchronized boolean tx(SBody body) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (!body.run(db, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount())) return false;
            db.setTransactionSuccessful();
            return true;
        } catch (Exception e) {
            return false;
        } finally { db.endTransaction(); }
    }

    /** The one session that is active or paused, or null. The unique index allows at most one. */
    private static Open openSession(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT id, card_id, mode, planned_s, active_s, status, run_wall, run_elapsed, boot_count, last_seen_wall"
                + " FROM work_sessions WHERE status IN ('active','paused') LIMIT 1", null)) {
            if (!c.moveToFirst()) return null;
            Open o = new Open();
            o.id = c.getLong(0); o.cardId = c.getLong(1);
            o.s = new Timer.S("countdown".equals(c.getString(2)), c.getLong(3), c.getLong(4), c.getString(5), c.getLong(6), c.getLong(7), c.getLong(8), c.getLong(9));
            return o;
        }
    }

    private static String cardTitle(SQLiteDatabase db, long cardId) {
        try (Cursor c = db.rawQuery("SELECT title FROM cards WHERE id=?", new String[]{"" + cardId})) {
            return c.moveToFirst() ? c.getString(0) : "";
        }
    }

    /** Writes what Timer decided: the session row and, when a stretch was closed, its interval. */
    private static void write(SQLiteDatabase db, long id, Timer.Outcome r) {
        ContentValues v = new ContentValues();
        v.put("status", r.status); v.put("active_s", r.activeS); v.put("last_seen_wall", r.lastSeen);
        if ("active".equals(r.status)) { v.put("run_wall", r.runWall); v.put("run_elapsed", r.runElapsed); v.put("boot_count", r.boot); }
        else { v.putNull("run_wall"); v.putNull("run_elapsed"); v.putNull("boot_count"); }
        if (r.endWall > 0) v.put("ended_wall", r.endWall);
        db.update("work_sessions", v, "id=?", new String[]{"" + id});
        if (r.ivSecs > 0) {
            ContentValues iv = new ContentValues();
            iv.put("session_id", id); iv.put("start_wall", r.ivStart); iv.put("end_wall", r.ivStart + r.ivSecs * 1000); iv.put("secs", r.ivSecs);
            db.insert("work_intervals", null, iv);
        }
    }

    /** Settles the open session against the clocks now (a countdown past its target, an unknown or unwatched stretch). Idempotent. Returns the countdown that finished, if one did. */
    synchronized Done recover() {
        final Done[] out = {null};
        tx((db, wall, el, boot) -> {
            Open o = openSession(db);
            if (o == null) return false;
            Timer.Outcome r = Timer.settle(o.s, wall, el, boot, Timer.RECOVER, 0);
            if (!r.changed) return false;
            write(db, o.id, r);
            if ("done".equals(r.status)) out[0] = new Done(o.id, o.cardId, r.activeS, cardTitle(db, o.cardId));
            return true;
        });
        return out[0];
    }

    /** Starts a session on a card; returns its id, or 0 when another session is open, the card is gone or the numbers are wrong. */
    synchronized long startSession(final long cardId, final String mode, final long plannedS) {
        final boolean countdown = "countdown".equals(mode);
        if (!countdown && !"stopwatch".equals(mode)) return 0;
        if (countdown && (plannedS < 60 || plannedS > 12 * 3600)) return 0;
        final long[] id = {0};
        tx((db, wall, el, boot) -> {
            if (openSession(db) != null) return false; // one at a time (the unique index says the same)
            try (Cursor c = db.rawQuery("SELECT 1 FROM cards WHERE id=? AND archived=0", new String[]{"" + cardId})) {
                if (!c.moveToFirst()) return false;
            }
            ContentValues v = new ContentValues();
            v.put("card_id", cardId); v.put("mode", mode); v.put("started_wall", wall); v.put("active_s", 0); v.put("status", "active");
            if (countdown) v.put("planned_s", plannedS);
            v.put("run_wall", wall); v.put("run_elapsed", el); v.put("boot_count", boot); v.put("last_seen_wall", wall);
            id[0] = db.insertOrThrow("work_sessions", null, v);
            return true;
        });
        if (id[0] > 0) changed();
        return id[0];
    }

    synchronized boolean pauseSession() { return closeOpen(Timer.PAUSE); }

    synchronized boolean stopSession() { return closeOpen(Timer.STOP); }

    private boolean closeOpen(final int action) {
        boolean ok = closeOpenTx(action);
        if (ok) changed();
        return ok;
    }

    private boolean closeOpenTx(final int action) {
        return tx((db, wall, el, boot) -> {
            Open o = openSession(db);
            if (o == null) return false;
            long pausedEnd = 0;
            if (action == Timer.STOP && "paused".equals(o.s.status)) {
                try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(end_wall), (SELECT started_wall FROM work_sessions WHERE id=?)) FROM work_intervals WHERE session_id=?", new String[]{"" + o.id, "" + o.id})) {
                    if (c.moveToFirst()) pausedEnd = c.getLong(0);
                }
            }
            Timer.Outcome r = Timer.settle(o.s, wall, el, boot, action, pausedEnd);
            if (!r.changed) return false;
            write(db, o.id, r);
            return true;
        });
    }

    synchronized boolean resumeSession() {
        boolean ok = resumeTx();
        if (ok) changed();
        return ok;
    }

    private boolean resumeTx() {
        return tx((db, wall, el, boot) -> {
            Open o = openSession(db);
            if (o == null) return false;
            Timer.Outcome r = Timer.resume(o.s, wall, el, boot);
            if (!r.changed) return false;
            write(db, o.id, r);
            return true;
        });
    }

    /** The user's own number for a finished, stopped or uncertain session. The old value is kept in session_corrections; an uncertain session becomes stopped. */
    synchronized boolean correctSession(final long sessionId, final int minutes, String reason) {
        final String why = Flow.clean(reason, 200);
        if (why == null || minutes < 0 || minutes > 24 * 60) return false;
        return tx((db, wall, el, boot) -> {
            String status; long old;
            try (Cursor c = db.rawQuery("SELECT status, active_s FROM work_sessions WHERE id=?", new String[]{"" + sessionId})) {
                if (!c.moveToFirst()) return false;
                status = c.getString(0); old = c.getLong(1);
            }
            boolean uncertain = "uncertain".equals(status);
            if (!uncertain && !"done".equals(status) && !"stopped".equals(status)) return false; // an open session is stopped, not corrected
            long now = minutes * 60L;
            if (now == old && !uncertain) return false;
            ContentValues cv = new ContentValues();
            cv.put("session_id", sessionId); cv.put("at", wall); cv.put("old_active_s", old); cv.put("new_active_s", now); cv.put("reason", why);
            db.insert("session_corrections", null, cv);
            ContentValues v = new ContentValues();
            v.put("active_s", now);
            if (uncertain) v.put("status", "stopped");
            db.update("work_sessions", v, "id=?", new String[]{"" + sessionId});
            return true;
        });
    }

    /** "Keep": the user accepts what the clocks measured for an uncertain session. It becomes stopped; the choice is logged in session_corrections (old = new). */
    synchronized boolean keepSession(final long sessionId) {
        return tx((db, wall, el, boot) -> {
            long active;
            try (Cursor c = db.rawQuery("SELECT active_s FROM work_sessions WHERE id=? AND status='uncertain'", new String[]{"" + sessionId})) {
                if (!c.moveToFirst()) return false;
                active = c.getLong(0);
            }
            ContentValues cv = new ContentValues();
            cv.put("session_id", sessionId); cv.put("at", wall); cv.put("old_active_s", active); cv.put("new_active_s", active); cv.put("reason", "Kept as measured");
            db.insert("session_corrections", null, cv);
            ContentValues v = new ContentValues();
            v.put("status", "stopped");
            db.update("work_sessions", v, "id=?", new String[]{"" + sessionId});
            return true;
        });
    }

    /**
     * The optional "What did you do?" of an ended session that is not uncertain (the same sessions that have a log line). Empty text clears it.
     * One transaction: the memo and a card_events row of type "memo" for the session's card. It is not a time correction and writes no session_corrections row.
     */
    synchronized boolean setMemo(final long sessionId, String text) {
        final String memo = SessionLog.clean(text);
        return tx((db, wall, el, boot) -> {
            long card; String status, old;
            try (Cursor c = db.rawQuery("SELECT card_id, status, memo FROM work_sessions WHERE id=?", new String[]{"" + sessionId})) {
                if (!c.moveToFirst()) return false;
                card = c.getLong(0); status = c.getString(1); old = c.isNull(2) ? null : c.getString(2);
            }
            if (!SessionLog.shows(status)) return false;
            if (memo == null ? old == null : memo.equals(old)) return false;
            ContentValues v = new ContentValues();
            if (memo == null) v.putNull("memo"); else v.put("memo", memo);
            db.update("work_sessions", v, "id=?", new String[]{"" + sessionId});
            event(db, card, wall, "memo", null, null, null, null, "session " + sessionId);
            return true;
        });
    }

    /** When the alarm should ring (elapsedRealtime clock), or -1 when no alarm is needed. */
    synchronized long alarmElapsed() {
        Open o = openSession(getReadableDatabase());
        return o == null ? -1 : Timer.alarmElapsed(o.s, bootCount());
    }

    /** What the page needs each second: the open session with its live seconds, every uncertain session, and the latest closed one. */
    synchronized String timerJson() throws Exception {
        SQLiteDatabase db = getReadableDatabase();
        JSONObject out = new JSONObject();
        Open o = openSession(db);
        if (o == null) out.put("open", JSONObject.NULL);
        else {
            long wall = System.currentTimeMillis(), el = SystemClock.elapsedRealtime();
            out.put("open", new JSONObject().put("id", o.id).put("card", o.cardId).put("title", cardTitle(db, o.cardId))
                    .put("countdown", o.s.countdown).put("planned", o.s.plannedS).put("status", o.s.status)
                    .put("active", Timer.liveSecs(o.s, wall, el, bootCount())));
        }
        JSONArray unsure = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT s.id, s.card_id, c.title, s.active_s FROM work_sessions s JOIN cards c ON c.id=s.card_id WHERE s.status='uncertain' ORDER BY s.id", null)) {
            while (c.moveToNext()) unsure.put(new JSONObject().put("id", c.getLong(0)).put("card", c.getLong(1)).put("title", c.getString(2)).put("active", c.getLong(3)));
        }
        out.put("uncertain", unsure);
        try (Cursor c = db.rawQuery("SELECT s.id, s.card_id, c.title, s.status, s.mode, s.active_s, s.ended_wall, s.memo FROM work_sessions s JOIN cards c ON c.id=s.card_id"
                + " WHERE s.status IN ('done','stopped','uncertain') ORDER BY s.id DESC LIMIT 1", null)) {
            if (c.moveToFirst()) out.put("last", new JSONObject().put("id", c.getLong(0)).put("card", c.getLong(1)).put("title", c.getString(2)).put("status", c.getString(3))
                    .put("countdown", "countdown".equals(c.getString(4))).put("active", c.getLong(5)).put("ended", c.isNull(6) ? 0 : c.getLong(6)).put("memo", c.isNull(7) ? "" : c.getString(7)));
        }
        return out.toString();
    }

    /** A card's sessions, newest first, for its sheet. */
    synchronized String sessionsJson(long cardId) throws Exception {
        SQLiteDatabase db = getReadableDatabase();
        JSONArray a = new JSONArray();
        try (Cursor c = db.rawQuery("SELECT id, mode, planned_s, started_wall, active_s, status, (SELECT COUNT(*) FROM session_corrections WHERE session_id=work_sessions.id), memo"
                + " FROM work_sessions WHERE card_id=? ORDER BY started_wall DESC, id DESC LIMIT 30", new String[]{"" + cardId})) {
            while (c.moveToNext()) {
                String memo = c.isNull(7) ? null : c.getString(7), ln = SessionLog.lineFor(c.getString(5), c.getLong(3), c.getLong(4), memo, java.util.TimeZone.getDefault());
                a.put(new JSONObject().put("id", c.getLong(0)).put("countdown", "countdown".equals(c.getString(1))).put("planned", c.getLong(2))
                        .put("started", c.getLong(3)).put("active", c.getLong(4)).put("status", c.getString(5)).put("corrected", c.getInt(6) > 0)
                        .put("memo", memo == null ? "" : memo).put("line", ln == null ? "" : ln)); // line "" = this session has no log line
            }
        }
        return a.toString();
    }

    // ---- Phase 5: statistics, the adviser, backup and exports. The rules are in Stats, Adviser, Backup and Export; this part reads rows and writes them back. ----

    /** Every table the statistics need, as plain rows, with "now" and the phone's time zone. */
    private static Stats.Input input(SQLiteDatabase db) {
        Stats.Input in = new Stats.Input(System.currentTimeMillis(), java.util.TimeZone.getDefault());
        try (Cursor c = db.rawQuery("SELECT id, name, role, ord, wip_limit, archived FROM columns ORDER BY id", null)) {
            while (c.moveToNext()) in.cols.add(new Stats.Col(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.isNull(4) ? 0 : c.getInt(4), c.getInt(5) != 0));
        }
        try (Cursor c = db.rawQuery("SELECT id, name FROM families ORDER BY id", null)) {
            while (c.moveToNext()) in.fams.add(new Stats.Fam(c.getLong(0), c.isNull(1) ? "" : c.getString(1)));
        }
        try (Cursor c = db.rawQuery("SELECT id, parent_id, family_id, created, archived, column_id, rank, title, note, next_step, due FROM cards ORDER BY id", null)) {
            while (c.moveToNext()) { Stats.Card k = new Stats.Card(c.getLong(0), longOrNull(c, 1), longOrNull(c, 2), c.getLong(3), c.getInt(4) != 0, c.getLong(5), c.getInt(6), c.getString(7), c.getString(8), c.isNull(9) ? null : c.getString(9)); k.due = c.isNull(10) ? null : c.getString(10); in.cards.add(k); }
        }
        try (Cursor c = db.rawQuery("SELECT id, card_id, at, type, from_col, to_col, from_rank, to_rank, info FROM card_events ORDER BY id", null)) {
            while (c.moveToNext()) in.events.add(new Stats.Ev(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3), longOrNull(c, 4), longOrNull(c, 5),
                    c.isNull(6) ? null : Integer.valueOf(c.getInt(6)), c.isNull(7) ? null : Integer.valueOf(c.getInt(7)), c.isNull(8) ? null : c.getString(8)));
        }
        try (Cursor c = db.rawQuery("SELECT id, card_id, mode, planned_s, status, active_s, started_wall, COALESCE(ended_wall, 0), memo FROM work_sessions ORDER BY id", null)) {
            while (c.moveToNext()) in.sessions.add(new Stats.Sess(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getString(4), c.getLong(5), c.getLong(6), c.getLong(7), c.isNull(8) ? null : c.getString(8)));
        }
        try (Cursor c = db.rawQuery("SELECT id, session_id, start_wall, end_wall FROM work_intervals ORDER BY id", null)) {
            while (c.moveToNext()) in.intervals.add(new Stats.Iv(c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3)));
        }
        try (Cursor c = db.rawQuery("SELECT session_id, old_active_s, new_active_s FROM session_corrections ORDER BY id", null)) {
            while (c.moveToNext()) in.corrections.add(new Stats.Corr(c.getLong(0), c.getLong(1), c.getLong(2)));
        }
        return in;
    }

    /** The numbers of one period (0 today, 1 week, 2 month, 3 all) for the statistics screen. -1 means "not enough to say". */
    synchronized String statsJson(int period) throws Exception {
        if (period < Stats.TODAY || period > Stats.ALL) period = Stats.WEEK;
        Stats.Input in = input(getReadableDatabase());
        Stats.Result r = Stats.compute(in, period);
        JSONObject o = new JSONObject().put("period", period).put("from", r.from).put("to", r.to).put("focusS", r.focusS).put("finished", r.finished)
                .put("wip", r.wip).put("waiting", r.waitingNow);
        o.put("cycle", new JSONObject().put("n", r.cycleN).put("median", r.cycleMedianMs).put("p85", r.cycleP85Ms));
        o.put("lead", new JSONObject().put("n", r.leadN).put("median", r.leadMedianMs));
        o.put("age", new JSONObject().put("n", r.ageN).put("oldest", r.ageOldestMs).put("median", r.ageMedianMs));
        o.put("flow", r.flow).put("flowN", r.flowN);
        o.put("sessions", new JSONObject().put("full", r.sessFull).put("shorter", r.sessShorter).put("stopwatch", r.sessStopwatch));
        if (r.daily != null) {
            JSONArray days = new JSONArray();
            for (int i = 0; i < r.daily.length; i++) days.put(new JSONObject().put("start", r.dayStarts[i]).put("secs", r.daily[i]));
            o.put("days", days);
        }
        JSONArray fams = new JSONArray();
        for (Stats.FamRow f : r.fams)
            fams.put(new JSONObject().put("id", f.id).put("name", f.name).put("focusS", f.focusS).put("finished", f.finished).put("total", f.total)
                    .put("cycleN", f.cycleN).put("cycleMedian", f.cycleMedianMs).put("waitMs", f.waitMs));
        return o.put("fams", fams).toString();
    }

    /** A small stored setting (the prefs table is part of the backup). */
    synchronized String pref(String k, String def) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT v FROM prefs WHERE k=?", new String[]{k})) {
            return c.moveToFirst() && !c.isNull(0) ? c.getString(0) : def;
        }
    }
    synchronized void setPref(String k, String v) {
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO prefs(k, v) VALUES(?, ?)", new Object[]{k, v});
    }

    /** What the pages of the weekly review list (rules in Review): finished this week, Waiting, Doing, Later, Someday. */
    synchronized String reviewJson() throws Exception {
        Review.Data d = Review.data(input(getReadableDatabase()));
        JSONArray fin = new JSONArray();
        for (String t : d.week.titles) fin.put(t);
        JSONObject o = new JSONObject().put("finished", fin).put("focusS", d.week.focusS);
        JSONArray w = new JSONArray(), dg = new JSONArray(), l = new JSONArray(), sd = new JSONArray();
        for (Review.Item i : d.waiting) {
            JSONObject x = new JSONObject().put("id", i.id).put("title", i.title).put("days", i.days);
            if (i.reason != null) x.put("reason", i.reason);
            w.put(x);
        }
        for (Review.Item i : d.doing) dg.put(new JSONObject().put("id", i.id).put("title", i.title));
        for (Review.Item i : d.later) l.put(new JSONObject().put("id", i.id).put("title", i.title).put("someday", i.someday));
        for (Review.Item i : d.someday) sd.put(new JSONObject().put("id", i.id).put("title", i.title));
        return o.put("waiting", w).put("doing", dg).put("later", l).put("someday", sd).toString();
    }

    private static final String ADV = "adv:";

    /** The one quiet note for the Doing screen, or "{}". */
    synchronized String adviserJson() throws Exception {
        SQLiteDatabase db = getReadableDatabase();
        java.util.Map<String, String> dismissed = new java.util.HashMap<>();
        try (Cursor c = db.rawQuery("SELECT k, v FROM prefs WHERE k LIKE 'adv:%'", null)) {
            while (c.moveToNext()) dismissed.put(c.getString(0), c.isNull(1) ? "" : c.getString(1));
        }
        Adviser.Note n = Adviser.pick(input(db), dismissed);
        if (n == null) return "{}";
        JSONObject o = new JSONObject().put("rule", n.rule).put("card", n.card).put("key", n.key).put("sig", n.sig);
        if (n.card > 0) o.put("title", cardTitle(db, n.card));
        if (n.reason != null) o.put("reason", n.reason);
        return o.toString();
    }

    /** "Not now": the note of this key stays away while the state it was dismissed in is the same. */
    synchronized boolean adviserDismiss(String key, String sig) {
        if (key == null || !key.startsWith(ADV) || key.length() > 40 || sig == null || sig.length() > 40) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("INSERT OR REPLACE INTO prefs(k, v) VALUES(?, ?)", new Object[]{key, sig});
        return true;
    }

    /** Every table as it is, for the backup file. Nothing is left out and nothing is changed on the way. */
    synchronized Backup.Snap backupSnap(String appVersion) throws Exception {
        SQLiteDatabase db = getReadableDatabase();
        Backup.Snap s = new Backup.Snap();
        long now = System.currentTimeMillis();
        s.schema = VERSION; s.app = appVersion; s.exportedMs = now; s.exported = Export.iso(now, java.util.TimeZone.getDefault());
        for (String t : Backup.TABLES) {
            try (Cursor c = db.rawQuery("SELECT * FROM " + t + " ORDER BY " + (t.equals("prefs") ? "k" : "id"), null)) {
                Backup.Table tb = new Backup.Table(java.util.Arrays.asList(c.getColumnNames()));
                while (c.moveToNext()) {
                    List<Object> row = new ArrayList<>();
                    for (int i = 0; i < c.getColumnCount(); i++) {
                        switch (c.getType(i)) {
                            case Cursor.FIELD_TYPE_NULL: row.add(null); break;
                            case Cursor.FIELD_TYPE_INTEGER: row.add(Long.valueOf(c.getLong(i))); break;
                            case Cursor.FIELD_TYPE_FLOAT: row.add(Double.valueOf(c.getDouble(i))); break;
                            case Cursor.FIELD_TYPE_STRING: row.add(c.getString(i)); break;
                            default: throw new Exception("Table " + t + " holds a value that is not a number or text");
                        }
                    }
                    tb.rows.add(row);
                }
                s.tables.put(t, tb);
            }
        }
        return s;
    }

    /**
     * Replaces every table by the rows of a backup, in one transaction. The file is checked first (Backup.check); the foreign keys are
     * checked inside the transaction before it is committed; any failure rolls everything back and the board stays as it was.
     * Returns null when done, else the reason in plain words.
     */
    synchronized String restore(Backup.Snap s) {
        String bad = Backup.check(s, VERSION);
        if (bad != null) return bad;
        SQLiteDatabase db = getWritableDatabase();
        db.setForeignKeyConstraintsEnabled(false); // parents and children are inserted together; the check below is the guard
        db.beginTransaction();
        String why = null;
        try {
            for (int i = Backup.TABLES.length - 1; i >= 0; i--) db.delete(Backup.TABLES[i], null, null);
            for (String t : Backup.TABLES) {
                Backup.Table tb = s.tables.get(t);
                if (tb == null) continue;
                for (List<Object> row : tb.rows) {
                    ContentValues v = new ContentValues();
                    for (int i = 0; i < tb.cols.size(); i++) {
                        Object x = row.get(i);
                        String col = tb.cols.get(i);
                        if (x == null) v.putNull(col);
                        else if (x instanceof Long) v.put(col, (Long) x);
                        else if (x instanceof Double) v.put(col, (Double) x);
                        else v.put(col, (String) x);
                    }
                    db.insertOrThrow(t, null, v);
                }
            }
            try (Cursor c = db.rawQuery("PRAGMA foreign_key_check", null)) {
                if (c.moveToFirst()) throw new IllegalStateException("some rows point to rows that are not there");
            }
            db.setTransactionSuccessful();
        } catch (Exception e) {
            why = "The backup could not be restored (" + e.getMessage() + "). Nothing was changed.";
        } finally {
            db.endTransaction();
            db.setForeignKeyConstraintsEnabled(true);
        }
        if (why == null) { undoSnap = null; changed(); }
        return why;
    }

    /** The text of one export: "backup", "markdown", "csv_sessions", "csv_intervals" or "csv_events"; null for another kind. */
    synchronized String exportText(String kind, String appVersion) throws Exception {
        if ("backup".equals(kind)) return Backup.write(backupSnap(appVersion));
        SQLiteDatabase db = getReadableDatabase();
        Stats.Input in = input(db);
        if ("markdown".equals(kind)) {
            String board = "";
            try (Cursor c = db.rawQuery("SELECT name FROM boards ORDER BY ord, id LIMIT 1", null)) { if (c.moveToFirst()) board = c.getString(0); }
            return Export.markdown(in, Stats.compute(in, Stats.WEEK), board, appVersion);
        }
        if ("csv_sessions".equals(kind)) return Export.sessionsCsv(in);
        if ("csv_intervals".equals(kind)) return Export.intervalsCsv(in);
        if ("csv_events".equals(kind)) return Export.eventsCsv(in);
        return null;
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
        event(db, card, at, type, fromCol, toCol, fromRank, toRank, null);
    }

    static void event(SQLiteDatabase db, long card, long at, String type, Long fromCol, Long toCol, Integer fromRank, Integer toRank, String info) {
        ContentValues v = new ContentValues();
        if (info != null) v.put("info", info);
        v.put("card_id", card); v.put("at", at); v.put("type", type);
        if (fromCol != null) v.put("from_col", fromCol);
        if (toCol != null) v.put("to_col", toCol);
        if (fromRank != null) v.put("from_rank", fromRank);
        if (toRank != null) v.put("to_rank", toRank);
        db.insert("card_events", null, v);
    }
}
