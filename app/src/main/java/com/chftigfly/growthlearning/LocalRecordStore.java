package com.chftigfly.growthlearning;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Small offline-first SQLite store for learning notes and media metadata. */
public final class LocalRecordStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "growth-learning.db";
    private static final int DB_VERSION = 1;

    public LocalRecordStore(Context context) { super(context, DB_NAME, null, DB_VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE records (id TEXT PRIMARY KEY, title TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL, synced INTEGER NOT NULL DEFAULT 0)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Preserve user data; future schema migrations should be additive.
    }

    public synchronized void save(String id, String title, String body, long createdAt) {
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("title", title);
        values.put("body", body);
        values.put("created_at", createdAt);
        values.put("synced", 0);
        getWritableDatabase().insertWithOnConflict("records", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void markSynced(String id) {
        ContentValues values = new ContentValues();
        values.put("synced", 1);
        getWritableDatabase().update("records", values, "id=?", new String[]{id});
    }

    public synchronized List<Record> all() { return query("SELECT id,title,body,created_at,synced FROM records ORDER BY created_at DESC LIMIT 30", null); }
    public synchronized List<Record> pending() { return query("SELECT id,title,body,created_at,synced FROM records WHERE synced=0 ORDER BY created_at ASC", null); }

    private List<Record> query(String sql, String[] args) {
        List<Record> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, args)) {
            while (c.moveToNext()) rows.add(new Record(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getInt(4) == 1));
        }
        return rows;
    }

    public static final class Record {
        public final String id, title, body;
        public final long createdAt;
        public final boolean synced;
        Record(String id, String title, String body, long createdAt, boolean synced) {
            this.id=id; this.title=title; this.body=body; this.createdAt=createdAt; this.synced=synced;
        }
    }
}
