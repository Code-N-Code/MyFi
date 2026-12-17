package com.codencode.myfi.feature.history.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.NonNull;

final class MyFiDatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "myfi.db";
    private static final int DATABASE_VERSION = 1;

    static final String TABLE_TRANSFERS = "transfers";
    static final String COL_ID = "_id";
    static final String COL_TITLE = "title";
    static final String COL_PEER_NAME = "peer_name";
    static final String COL_SIZE_BYTES = "size_bytes";
    static final String COL_DIRECTION = "direction";
    static final String COL_KIND = "kind";
    static final String COL_TIMESTAMP = "timestamp_millis";
    static final String COL_LOCAL_URI = "local_uri";

    MyFiDatabaseHelper(@NonNull Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_TRANSFERS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TITLE + " TEXT NOT NULL, "
                + COL_PEER_NAME + " TEXT NOT NULL, "
                + COL_SIZE_BYTES + " INTEGER NOT NULL DEFAULT 0, "
                + COL_DIRECTION + " TEXT NOT NULL, "
                + COL_KIND + " TEXT NOT NULL, "
                + COL_TIMESTAMP + " INTEGER NOT NULL, "
                + COL_LOCAL_URI + " TEXT"
                + ")");

        db.execSQL("CREATE INDEX idx_transfers_timestamp ON "
                + TABLE_TRANSFERS + " (" + COL_TIMESTAMP + " DESC)");
        db.execSQL("CREATE INDEX idx_transfers_peer ON "
                + TABLE_TRANSFERS + " (" + COL_PEER_NAME + ", " + COL_TIMESTAMP + " ASC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_TRANSFERS);
        onCreate(db);
    }
}
