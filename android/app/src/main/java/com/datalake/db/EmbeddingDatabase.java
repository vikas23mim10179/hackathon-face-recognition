package com.datalake.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Local SQLite database for:
 * 1. Face embeddings (enrolled users)
 * 2. Attendance logs (offline records pending AWS sync)
 *
 * Data survives app restarts — fully offline capable
 */
public class EmbeddingDatabase extends SQLiteOpenHelper {

    private static final String DB_NAME    = "facedb.sqlite";
    private static final int    DB_VERSION = 1;

    // Table: embeddings
    private static final String TABLE_EMBEDDINGS = "embeddings";
    // Table: attendance
    private static final String TABLE_ATTENDANCE = "attendance";

    public EmbeddingDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // Store enrolled face embeddings as binary blob
        db.execSQL("CREATE TABLE " + TABLE_EMBEDDINGS + " (" +
            "user_id    TEXT    PRIMARY KEY, " +
            "embedding  BLOB    NOT NULL, " +
            "created_at INTEGER DEFAULT (strftime('%s','now'))" +
        ")");

        // Store attendance records locally until synced to AWS
        db.execSQL("CREATE TABLE " + TABLE_ATTENDANCE + " (" +
            "id         INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "user_id    TEXT    NOT NULL, " +
            "timestamp  INTEGER NOT NULL, " +
            "confidence REAL    NOT NULL, " +
            "synced     INTEGER DEFAULT 0" +
        ")");

        // Index for fast unsynced record lookup
        db.execSQL("CREATE INDEX idx_attendance_synced ON " + TABLE_ATTENDANCE + "(synced)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_EMBEDDINGS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_ATTENDANCE);
        onCreate(db);
    }

    // ─── EMBEDDINGS ──────────────────────────────────────────────

    /**
     * Save or update face embedding for a user
     */
    public void saveEmbedding(String userId, float[] embedding) {
        ContentValues cv = new ContentValues();
        cv.put("user_id",   userId);
        cv.put("embedding", floatArrayToBytes(embedding));
        getWritableDatabase().insertWithOnConflict(
            TABLE_EMBEDDINGS, null, cv, SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    /**
     * Load all embeddings for matching
     * @return Map of userId -> embedding float array
     */
    public Map<String, float[]> getAllEmbeddings() {
        Map<String, float[]> map = new HashMap<>();
        Cursor c = getReadableDatabase().rawQuery(
            "SELECT user_id, embedding FROM " + TABLE_EMBEDDINGS, null
        );
        while (c.moveToNext()) {
            map.put(c.getString(0), bytesToFloatArray(c.getBlob(1)));
        }
        c.close();
        return map;
    }

    /**
     * Delete enrollment for a user
     */
    public void deleteEmbedding(String userId) {
        getWritableDatabase().delete(
            TABLE_EMBEDDINGS, "user_id = ?", new String[]{userId}
        );
    }

    // ─── ATTENDANCE ──────────────────────────────────────────────

    /**
     * Log a successful face match as an attendance record
     */
    public void logAttendance(String userId, float confidence) {
        ContentValues cv = new ContentValues();
        cv.put("user_id",    userId);
        cv.put("timestamp",  System.currentTimeMillis());
        cv.put("confidence", confidence);
        cv.put("synced",     0);
        getWritableDatabase().insert(TABLE_ATTENDANCE, null, cv);
    }

    /**
     * Get all unsynced attendance records as JSON for AWS upload
     */
    public JSONObject getUnSyncedAttendanceJson() throws Exception {
        JSONArray records = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery(
            "SELECT id, user_id, timestamp, confidence FROM " +
            TABLE_ATTENDANCE + " WHERE synced = 0", null
        );
        while (c.moveToNext()) {
            JSONObject rec = new JSONObject();
            rec.put("id",         c.getInt(0));
            rec.put("userId",     c.getString(1));
            rec.put("timestamp",  c.getLong(2));
            rec.put("confidence", c.getDouble(3));
            records.put(rec);
        }
        c.close();

        JSONObject payload = new JSONObject();
        payload.put("attendance", records);
        payload.put("deviceTime", System.currentTimeMillis());
        return payload;
    }

    /**
     * Mark all attendance records as synced
     */
    public void markAttendanceSynced() {
        ContentValues cv = new ContentValues();
        cv.put("synced", 1);
        getWritableDatabase().update(TABLE_ATTENDANCE, cv, "synced = 0", null);
    }

    /**
     * Delete all synced records (call after confirmed AWS upload)
     */
    public void purgeAfterSync() {
        getWritableDatabase().delete(TABLE_ATTENDANCE, "synced = 1", null);
    }

    // ─── SERIALIZATION ───────────────────────────────────────────

    private byte[] floatArrayToBytes(float[] arr) {
        ByteBuffer buf = ByteBuffer.allocate(arr.length * 4);
        for (float f : arr) buf.putFloat(f);
        return buf.array();
    }

    private float[] bytesToFloatArray(byte[] bytes) {
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        float[] arr = new float[bytes.length / 4];
        for (int i = 0; i < arr.length; i++) arr[i] = buf.getFloat();
        return arr;
    }
}
