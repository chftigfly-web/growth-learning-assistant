package com.chftigfly.growthlearning;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Offline-first SQLite store for learning notes and media metadata. */
public final class LocalRecordStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "growth-learning.db";
    private static final int DB_VERSION = 2;

    public LocalRecordStore(Context context) { super(context, DB_NAME, null, DB_VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE records (id TEXT PRIMARY KEY, title TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL, synced INTEGER NOT NULL DEFAULT 0, media_path TEXT)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE records ADD COLUMN media_path TEXT");
    }

    public synchronized void save(String id, String title, String body, long createdAt) {
        save(id, title, body, createdAt, null);
    }

    public synchronized void save(String id, String title, String body, long createdAt, String mediaPath) {
        ContentValues values = new ContentValues();
        values.put("id", id);
        values.put("title", title);
        values.put("body", body);
        values.put("created_at", createdAt);
        values.put("synced", 0);
        if (mediaPath == null) values.putNull("media_path"); else values.put("media_path", mediaPath);
        getWritableDatabase().insertWithOnConflict("records", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized void markSynced(String id) {
        ContentValues values = new ContentValues();
        values.put("synced", 1);
        getWritableDatabase().update("records", values, "id=?", new String[]{id});
    }

    public synchronized List<Record> all() {
        return query("SELECT id,title,body,created_at,synced,media_path FROM records ORDER BY created_at DESC LIMIT 30");
    }
    public synchronized List<Record> pending() {
        return query("SELECT id,title,body,created_at,synced,media_path FROM records WHERE synced=0 ORDER BY created_at ASC");
    }

    private List<Record> query(String sql) {
        List<Record> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, null)) {
            while (c.moveToNext()) rows.add(new Record(c.getString(0), c.getString(1), c.getString(2),
                    c.getLong(3), c.getInt(4) == 1, c.isNull(5) ? null : c.getString(5)));
        }
        return rows;
    }

    public static final class Record {
        public final String id, title, body, mediaPath;
        public final long createdAt;
        public final boolean synced;
        Record(String id, String title, String body, long createdAt, boolean synced, String mediaPath) {
            this.id=id; this.title=title; this.body=body; this.createdAt=createdAt; this.synced=synced; this.mediaPath=mediaPath;
        }
    }
}
