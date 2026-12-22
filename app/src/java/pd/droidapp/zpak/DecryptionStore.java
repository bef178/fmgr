package pd.droidapp.zpak;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.io.File;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import pd.util.PathOps;

public class DecryptionStore {

    private static final String DATABASE_NAME = "zpak.db";
    private static final int DATABASE_VERSION = 7;
    private static final String TABLE_FILES = "decryption_files";
    private static final String TABLE_PROGRESS = "decryption_progress";
    private static final String COLUMN_ID = "id";
    private static final String COLUMN_FILE_NAME = "file_name";
    private static final String COLUMN_SIZE = "size";
    private static final String COLUMN_SHA256 = "sha256";
    private static final String COLUMN_ENTRY_INDEX = "entry_index";
    private static final String COLUMN_PASSWORD = "password";
    private static final String COLUMN_CHARSET = "charset";
    private static final String COLUMN_PASSWORD_LENGTH = "password_length";
    private static final String COLUMN_PASSWORD_INDEX = "password_index";
    private static final String COLUMN_CREATED_AT = "created_at";
    private static final String COLUMN_UPDATED_AT = "updated_at";
    private static final String NOW_UTC = "strftime('%Y-%m-%dT%H:%M:%fZ','now')";

    private final Context context;

    public DecryptionStore(Context context) {
        this.context = context.getApplicationContext();
    }

    public Map<Integer, String> getPasswords(String sha256, long size) {
        Map<Integer, String> passwords = new LinkedHashMap<>();
        if (sha256 == null) {
            return passwords;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return passwords;
            }
            try (Cursor cursor = database.query(TABLE_FILES,
                    new String[]{COLUMN_ENTRY_INDEX, COLUMN_PASSWORD},
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ?",
                    new String[]{sha256, String.valueOf(size)}, null, null, null)) {
                while (cursor.moveToNext()) {
                    passwords.put(cursor.getInt(0), cursor.getString(1));
                }
            }
        }
        return passwords;
    }

    public void removePasswords(String sha256, long size) {
        if (sha256 == null) {
            return;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return;
            }
            database.delete(TABLE_FILES,
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ?",
                    new String[]{sha256, String.valueOf(size)});
        }
    }

    public void putPassword(String password, String fileName, long size, String sha256,
            int entryIndex) {
        if (fileName == null || sha256 == null || entryIndex < -1 || size < 0) {
            return;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return;
            }
            fileName = PathOps.singleton.basename(fileName);
            ContentValues values = new ContentValues();
            values.put(COLUMN_FILE_NAME, fileName);
            values.put(COLUMN_PASSWORD, password);
            int updated = database.update(TABLE_FILES, values,
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ? AND "
                            + COLUMN_ENTRY_INDEX + " = ?",
                    new String[]{sha256, String.valueOf(size), String.valueOf(entryIndex)});
            if (updated == 0) {
                values.put(COLUMN_SHA256, sha256);
                values.put(COLUMN_SIZE, size);
                values.put(COLUMN_ENTRY_INDEX, entryIndex);
                database.insert(TABLE_FILES, null, values);
            }
        }
    }

    public List<Progress> getProgress(String sha256, long size, int entryIndex) {
        List<Progress> progress = new ArrayList<>();
        if (sha256 == null || entryIndex < 0) {
            return progress;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return progress;
            }
            try (Cursor cursor = database.query(TABLE_PROGRESS,
                    new String[]{COLUMN_CHARSET, COLUMN_PASSWORD_LENGTH, COLUMN_PASSWORD_INDEX},
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ? AND "
                            + COLUMN_ENTRY_INDEX + " = ?",
                    new String[]{sha256, String.valueOf(size), String.valueOf(entryIndex)},
                    null, null, null)) {
                while (cursor.moveToNext()) {
                    progress.add(new Progress(cursor.getString(0), cursor.getInt(1),
                            parseIndex(cursor.getString(2))));
                }
            }
        }
        return progress;
    }

    public BigInteger getProgressIndex(String sha256, long size, int entryIndex,
            String charset, int passwordLength) {
        if (sha256 == null || entryIndex < 0) {
            return null;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return null;
            }
            try (Cursor cursor = database.query(TABLE_PROGRESS,
                    new String[]{COLUMN_PASSWORD_INDEX},
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ? AND "
                            + COLUMN_ENTRY_INDEX + " = ? AND " + COLUMN_CHARSET + " = ? AND "
                            + COLUMN_PASSWORD_LENGTH + " = ?",
                    new String[]{sha256, String.valueOf(size), String.valueOf(entryIndex),
                            charset, String.valueOf(passwordLength)}, null, null, null)) {
                return cursor.moveToFirst() ? parseIndex(cursor.getString(0)) : null;
            }
        }
    }

    public void putProgress(String fileName, long size, String sha256, int entryIndex,
            String charset, int passwordLength, BigInteger passwordIndex) {
        if (fileName == null || sha256 == null || entryIndex < 0 || charset == null
                || passwordIndex == null || size < 0) {
            return;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return;
            }
            fileName = PathOps.singleton.basename(fileName);
            ContentValues values = new ContentValues();
            values.put(COLUMN_FILE_NAME, fileName);
            values.put(COLUMN_PASSWORD_INDEX, passwordIndex.toString());
            int updated = database.update(TABLE_PROGRESS, values,
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ? AND "
                            + COLUMN_ENTRY_INDEX + " = ? AND " + COLUMN_CHARSET + " = ? AND "
                            + COLUMN_PASSWORD_LENGTH + " = ?",
                    new String[]{sha256, String.valueOf(size), String.valueOf(entryIndex),
                            charset, String.valueOf(passwordLength)});
            if (updated == 0) {
                values.put(COLUMN_SHA256, sha256);
                values.put(COLUMN_SIZE, size);
                values.put(COLUMN_ENTRY_INDEX, entryIndex);
                values.put(COLUMN_CHARSET, charset);
                values.put(COLUMN_PASSWORD_LENGTH, passwordLength);
                database.insert(TABLE_PROGRESS, null, values);
            }
        }
    }

    public void removeProgress(String sha256, long size, int entryIndex) {
        if (sha256 == null || entryIndex < 0) {
            return;
        }
        try (SQLiteDatabase database = openDatabase()) {
            if (database == null) {
                return;
            }
            database.delete(TABLE_PROGRESS,
                    COLUMN_SHA256 + " = ? AND " + COLUMN_SIZE + " = ? AND "
                            + COLUMN_ENTRY_INDEX + " = ?",
                    new String[]{sha256, String.valueOf(size), String.valueOf(entryIndex)});
        }
    }

    private static BigInteger parseIndex(String index) {
        try {
            return new BigInteger(index);
        } catch (NumberFormatException e) {
            return BigInteger.ZERO;
        }
    }

    private SQLiteDatabase openDatabase() {
        File directory = context.getExternalFilesDir(null);
        if (directory == null) {
            directory = context.getFilesDir();
        }
        if (!directory.exists() && !directory.mkdirs()) {
            return null;
        }
        SQLiteDatabase database = null;
        try {
            database = SQLiteDatabase.openOrCreateDatabase(
                    new File(directory, DATABASE_NAME), null);
            if (database.getVersion() < DATABASE_VERSION) {
                database.execSQL("DROP TABLE IF EXISTS " + TABLE_FILES);
                database.execSQL("DROP TABLE IF EXISTS " + TABLE_PROGRESS);
                database.setVersion(DATABASE_VERSION);
            }
            database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_FILES + " ("
                    + COLUMN_ID + " INTEGER PRIMARY KEY, "
                    + COLUMN_FILE_NAME + " TEXT NOT NULL, "
                    + COLUMN_SIZE + " INTEGER NOT NULL, "
                    + COLUMN_SHA256 + " TEXT NOT NULL, "
                    + COLUMN_ENTRY_INDEX + " INTEGER NOT NULL, "
                    + COLUMN_PASSWORD + " TEXT NOT NULL, "
                    + COLUMN_CREATED_AT + " TEXT NOT NULL DEFAULT (" + NOW_UTC + "), "
                    + COLUMN_UPDATED_AT + " TEXT NOT NULL DEFAULT (" + NOW_UTC + "), "
                    + "UNIQUE (" + COLUMN_SHA256 + ", " + COLUMN_SIZE + ", "
                    + COLUMN_ENTRY_INDEX + "))");
            database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_PROGRESS + " ("
                    + COLUMN_ID + " INTEGER PRIMARY KEY, "
                    + COLUMN_FILE_NAME + " TEXT NOT NULL, "
                    + COLUMN_SIZE + " INTEGER NOT NULL, "
                    + COLUMN_SHA256 + " TEXT NOT NULL, "
                    + COLUMN_ENTRY_INDEX + " INTEGER NOT NULL, "
                    + COLUMN_CHARSET + " TEXT NOT NULL, "
                    + COLUMN_PASSWORD_LENGTH + " INTEGER NOT NULL, "
                    + COLUMN_PASSWORD_INDEX + " TEXT NOT NULL, "
                    + COLUMN_CREATED_AT + " TEXT NOT NULL DEFAULT (" + NOW_UTC + "), "
                    + COLUMN_UPDATED_AT + " TEXT NOT NULL DEFAULT (" + NOW_UTC + "), "
                    + "UNIQUE (" + COLUMN_SHA256 + ", " + COLUMN_SIZE + ", "
                    + COLUMN_ENTRY_INDEX + ", " + COLUMN_CHARSET + ", "
                    + COLUMN_PASSWORD_LENGTH + "))");
            createUpdateTrigger(database, TABLE_FILES);
            createUpdateTrigger(database, TABLE_PROGRESS);
            return database;
        } catch (SQLiteException e) {
            if (database != null) {
                database.close();
            }
            return null;
        }
    }

    private static void createUpdateTrigger(SQLiteDatabase database, String table) {
        database.execSQL("CREATE TRIGGER IF NOT EXISTS " + table + "_update AFTER UPDATE ON "
                + table + " FOR EACH ROW WHEN NEW." + COLUMN_UPDATED_AT + " = OLD."
                + COLUMN_UPDATED_AT + " BEGIN"
                + " UPDATE " + table + " SET " + COLUMN_UPDATED_AT + " = " + NOW_UTC
                + " WHERE " + COLUMN_ID + " = NEW." + COLUMN_ID + ";"
                + " END");
    }

    public static final class Progress {

        public final String charset;
        public final int passwordLength;
        public final BigInteger passwordIndex;

        private Progress(String charset, int passwordLength, BigInteger passwordIndex) {
            this.charset = charset;
            this.passwordLength = passwordLength;
            this.passwordIndex = passwordIndex;
        }
    }
}
