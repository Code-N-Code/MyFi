package com.codencode.myfi.feature.history.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class TransferHistoryStore {

    public static final class TodayStats {
        public final int count;
        public final long totalBytes;

        public TodayStats(int count, long totalBytes) {
            this.count = count;
            this.totalBytes = totalBytes;
        }
    }

    private final MyFiDatabaseHelper dbHelper;

    public TransferHistoryStore(@NonNull Context context) {
        this.dbHelper = new MyFiDatabaseHelper(context);
    }

    public long addRecord(
            @NonNull String title,
            @NonNull String peerName,
            long sizeBytes,
            @NonNull TransferRecord.Direction direction,
            @NonNull TransferRecord.Kind kind,
            @Nullable String localUri
    ) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(MyFiDatabaseHelper.COL_TITLE, title);
        values.put(MyFiDatabaseHelper.COL_PEER_NAME, peerName);
        values.put(MyFiDatabaseHelper.COL_SIZE_BYTES, Math.max(0L, sizeBytes));
        values.put(MyFiDatabaseHelper.COL_DIRECTION, direction.name());
        values.put(MyFiDatabaseHelper.COL_KIND, kind.name());
        values.put(MyFiDatabaseHelper.COL_TIMESTAMP, System.currentTimeMillis());
        values.put(MyFiDatabaseHelper.COL_LOCAL_URI, localUri);
        return db.insert(MyFiDatabaseHelper.TABLE_TRANSFERS, null, values);
    }

    @NonNull
    public List<TransferRecord> getAllRecords() {
        return queryRecords(null, null, MyFiDatabaseHelper.COL_TIMESTAMP + " DESC, " + MyFiDatabaseHelper.COL_ID + " DESC", null);
    }

    @NonNull
    public List<TransferRecord> getRecordsForPeer(@NonNull String peerName) {
        return queryRecords(
                MyFiDatabaseHelper.COL_PEER_NAME + " = ?",
                new String[]{peerName},
                MyFiDatabaseHelper.COL_TIMESTAMP + " ASC, " + MyFiDatabaseHelper.COL_ID + " ASC",
                null
        );
    }

    @Nullable
    public TransferRecord getLatestRecord() {
        List<TransferRecord> rows = queryRecords(
                null,
                null,
                MyFiDatabaseHelper.COL_TIMESTAMP + " DESC, " + MyFiDatabaseHelper.COL_ID + " DESC",
                "1"
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    @NonNull
    public TodayStats getTodayStats() {
        long startOfToday = TransferRecord.startOfDayMillis(System.currentTimeMillis());
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(" + MyFiDatabaseHelper.COL_SIZE_BYTES + "), 0) "
                        + "FROM " + MyFiDatabaseHelper.TABLE_TRANSFERS
                        + " WHERE " + MyFiDatabaseHelper.COL_TIMESTAMP + " >= ?",
                new String[]{String.valueOf(startOfToday)}
        )) {
            if (cursor.moveToFirst()) {
                return new TodayStats(cursor.getInt(0), cursor.getLong(1));
            }
        }
        return new TodayStats(0, 0L);
    }

    public void clearAll() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(MyFiDatabaseHelper.TABLE_TRANSFERS, null, null);
    }

    @NonNull
    private List<TransferRecord> queryRecords(
            @Nullable String selection,
            @Nullable String[] selectionArgs,
            @NonNull String orderBy,
            @Nullable String limit
    ) {
        List<TransferRecord> records = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        try (Cursor cursor = db.query(
                MyFiDatabaseHelper.TABLE_TRANSFERS,
                null,
                selection,
                selectionArgs,
                null,
                null,
                orderBy,
                limit
        )) {
            int idIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_ID);
            int titleIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_TITLE);
            int peerIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_PEER_NAME);
            int sizeIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_SIZE_BYTES);
            int dirIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_DIRECTION);
            int kindIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_KIND);
            int timeIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_TIMESTAMP);
            int uriIdx = cursor.getColumnIndexOrThrow(MyFiDatabaseHelper.COL_LOCAL_URI);

            while (cursor.moveToNext()) {
                records.add(new TransferRecord(
                        cursor.getLong(idIdx),
                        cursor.getString(titleIdx),
                        cursor.getString(peerIdx),
                        cursor.getLong(sizeIdx),
                        parseDirection(cursor.getString(dirIdx)),
                        parseKind(cursor.getString(kindIdx)),
                        cursor.getLong(timeIdx),
                        cursor.getString(uriIdx)
                ));
            }
        }

        return records;
    }

    private static TransferRecord.Direction parseDirection(@Nullable String value) {
        try {
            return value != null ? TransferRecord.Direction.valueOf(value) : TransferRecord.Direction.SENT;
        } catch (IllegalArgumentException ignored) {
            return TransferRecord.Direction.SENT;
        }
    }

    private static TransferRecord.Kind parseKind(@Nullable String value) {
        try {
            return value != null ? TransferRecord.Kind.valueOf(value) : TransferRecord.Kind.FILE;
        } catch (IllegalArgumentException ignored) {
            return TransferRecord.Kind.FILE;
        }
    }
}
