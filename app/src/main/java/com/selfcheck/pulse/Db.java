package com.selfcheck.pulse;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Local SQLite store of every check-in. */
public final class Db extends SQLiteOpenHelper {
    public static final int PENDING = 0;
    public static final int DONE = 1;
    public static final int MISSED = 2;
    public static final int SKIPPED = 3;

    public static final class Entry {
        public long id;
        public long slot;        // when it rang (end of the block)
        public long blockStart;  // start of the block being rated
        public long answeredAt;
        public int rating;       // 1..5, 0 when not rated
        public String remark = "";
        public int status;
    }

    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    /** Tests run each case in a fresh simulated app, so drop the cached connection. */
    static synchronized void resetForTests() { instance = null; }

    private Db(Context c) { super(c, "pulse.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE entries (_id INTEGER PRIMARY KEY AUTOINCREMENT, slot INTEGER NOT NULL, "
                + "block_start INTEGER NOT NULL, answered_at INTEGER NOT NULL DEFAULT 0, rating INTEGER NOT NULL DEFAULT 0, "
                + "remark TEXT NOT NULL DEFAULT '', status INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX idx_slot ON entries(slot)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {}

    public long insertPending(long slot, long blockStart) {
        ContentValues v = new ContentValues();
        v.put("slot", slot);
        v.put("block_start", blockStart);
        v.put("status", PENDING);
        return getWritableDatabase().insert("entries", null, v);
    }

    /** Every unanswered prompt becomes missed (called when the next prompt rings). */
    public int markPendingMissed() {
        ContentValues v = new ContentValues();
        v.put("status", MISSED);
        return getWritableDatabase().update("entries", v, "status=?", new String[]{String.valueOf(PENDING)});
    }

    public void answer(long id, int rating, String remark) {
        ContentValues v = new ContentValues();
        v.put("rating", rating);
        v.put("remark", remark == null ? "" : remark.trim());
        v.put("status", DONE);
        v.put("answered_at", System.currentTimeMillis());
        getWritableDatabase().update("entries", v, "_id=?", new String[]{String.valueOf(id)});
    }

    public void setStatus(long id, int status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        getWritableDatabase().update("entries", v, "_id=?", new String[]{String.valueOf(id)});
    }

    public void delete(long id) {
        getWritableDatabase().delete("entries", "_id=?", new String[]{String.valueOf(id)});
    }

    public void clearAll() { getWritableDatabase().delete("entries", null, null); }

    public Entry find(long id) {
        List<Entry> l = query("_id=?", new String[]{String.valueOf(id)}, null);
        return l.isEmpty() ? null : l.get(0);
    }

    public Entry latestPending() {
        List<Entry> l = query("status=?", new String[]{String.valueOf(PENDING)}, "slot DESC LIMIT 1");
        return l.isEmpty() ? null : l.get(0);
    }

    /** Entries whose ring time is in [from, to), newest first. */
    public List<Entry> range(long from, long to) {
        return query("slot>=? AND slot<?", new String[]{String.valueOf(from), String.valueOf(to)}, "slot DESC");
    }

    public List<Entry> all() { return query(null, null, "slot DESC"); }

    private List<Entry> query(String where, String[] args, String order) {
        ArrayList<Entry> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query("entries", null, where, args, null, null, order);
        try {
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                e.slot = c.getLong(c.getColumnIndexOrThrow("slot"));
                e.blockStart = c.getLong(c.getColumnIndexOrThrow("block_start"));
                e.answeredAt = c.getLong(c.getColumnIndexOrThrow("answered_at"));
                e.rating = c.getInt(c.getColumnIndexOrThrow("rating"));
                e.remark = c.getString(c.getColumnIndexOrThrow("remark"));
                e.status = c.getInt(c.getColumnIndexOrThrow("status"));
                out.add(e);
            }
        } finally {
            c.close();
        }
        return out;
    }
}
