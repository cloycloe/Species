package com.example.species;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {

    private final Context appContext;

    private static final String DATABASE_NAME = "species_db";
    private static final int DATABASE_VERSION = 9;
    private static final String TABLE_SCANS = "scans";
    private static final String TABLE_USERS = "users";
    private static final String TABLE_HISTORICAL = "historical_records";
    private static final String TABLE_PENDING_CAPTURES = "pending_captures";

    // Column names for pending_captures
    private static final String COL_PC_LOCAL_ID = "local_id";
    private static final String COL_PC_DOC_ID = "doc_id";
    private static final String COL_PC_OWNER_UID = "owner_uid";
    private static final String COL_PC_PHOTO_PATH = "photo_path"; // local file/uri to upload later
    private static final String COL_PC_COMMON = "common_name";
    private static final String COL_PC_SCI = "scientific_name";
    private static final String COL_PC_DESC = "description";
    private static final String COL_PC_LAT = "latitude";
    private static final String COL_PC_LNG = "longitude";
    private static final String COL_PC_NOTES = "notes";
    private static final String COL_PC_OBSERVED_AT = "observed_at";
    private static final String COL_PC_TIME_ARRIVAL = "time_of_arrival";
    private static final String COL_PC_MODE_OBS = "mode_of_observation";
    private static final String COL_PC_START_TIME = "start_time";
    private static final String COL_PC_END_TIME = "end_time";
    private static final String COL_PC_CREATED_AT = "created_at";
    private static final String COL_PC_UPDATED_AT = "updated_at";
    private static final String COL_PC_SYNC_STATE = "sync_state"; // 0=pending,1=uploading,2=synced,3=failed
    private static final String COL_PC_LAST_ERROR = "last_error";

    public static final int CAPTURE_SYNC_PENDING = 0;
    public static final int CAPTURE_SYNC_UPLOADING = 1;
    public static final int CAPTURE_SYNC_SYNCED = 2;
    public static final int CAPTURE_SYNC_FAILED = 3;

    // Column names for historical_records
    private static final String COL_HIST_ID             = "record_id";        // PK (Firestore-compatible string)
    private static final String COL_HIST_SPECIES_KEY    = "species_key";
    private static final String COL_HIST_LAT            = "latitude";
    private static final String COL_HIST_LNG            = "longitude";
    private static final String COL_HIST_YEAR           = "year";
    private static final String COL_HIST_SEMESTER       = "semester";
    private static final String COL_HIST_STATION        = "station";
    private static final String COL_HIST_TIME_ARRIVAL   = "time_of_arrival";
    private static final String COL_HIST_MODE_OBS       = "mode_of_observation";
    private static final String COL_HIST_COUNT          = "record_count";
    private static final String COL_HIST_SITE           = "site";
    private static final String COL_HIST_BARANGAY       = "barangay";
    private static final String COL_HIST_ELEVATION      = "elevation_masl";
    private static final String COL_HIST_NOTES          = "hist_notes";
    private static final String COL_HIST_SOURCE         = "source_label";
    private static final String COL_HIST_UPDATED_AT     = "updated_at";
    private static final String COL_HIST_DELETED        = "is_deleted";       // soft-delete for sync

    // Column names for scans
    private static final String COLUMN_ID = "id";
    private static final String COLUMN_IMAGE_PATH = "image_path";
    private static final String COLUMN_SPECIES_NAME = "species_name";
    private static final String COLUMN_SCAN_DATE = "scan_date";
    private static final String COLUMN_NOTES = "notes";
    private static final String COLUMN_LATITUDE = "latitude";
    private static final String COLUMN_LONGITUDE = "longitude";
    // Cloud-backup metadata (for reinstall restore)
    private static final String COL_SCAN_CLOUD_ID = "cloud_id";       // Firestore doc id
    private static final String COL_SCAN_USER_UID = "user_uid";       // Firebase uid
    private static final String COL_SCAN_UPDATED_AT = "updated_at";   // millis
    private static final String COL_SCAN_DELETED = "is_deleted";      // 0/1
    private static final String COL_SCAN_NEEDS_SYNC = "needs_sync";   // 0/1
    private static final String COL_SCAN_SYNC_STATE = "sync_state";   // 0=pending,1=uploading,2=synced,3=failed
    private static final String COL_SCAN_LAST_SYNC_AT = "last_sync_at"; // millis (last successful sync)

    public static final int SCAN_SYNC_PENDING = 0;
    public static final int SCAN_SYNC_UPLOADING = 1;
    public static final int SCAN_SYNC_SYNCED = 2;
    public static final int SCAN_SYNC_FAILED = 3;

    // Column names for users
    private static final String COLUMN_USER_ID = "id";
    private static final String COLUMN_FULL_NAME = "full_name";
    private static final String COLUMN_EMAIL = "email";
    private static final String COLUMN_PASSWORD = "password";
    private static final String COLUMN_CREATED_AT = "created_at";
    private static final String COLUMN_ROLE = "role";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // Create scans table
        String createScansTable = "CREATE TABLE " + TABLE_SCANS + " (" +
                COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_IMAGE_PATH + " TEXT NOT NULL, " +
                COLUMN_SPECIES_NAME + " TEXT, " +
                COLUMN_SCAN_DATE + " TEXT NOT NULL, " +
                COLUMN_NOTES + " TEXT, " +
                COLUMN_LATITUDE + " REAL, " +
                COLUMN_LONGITUDE + " REAL, " +
                COL_SCAN_CLOUD_ID + " TEXT, " +
                COL_SCAN_USER_UID + " TEXT, " +
                COL_SCAN_UPDATED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                COL_SCAN_DELETED + " INTEGER NOT NULL DEFAULT 0, " +
                COL_SCAN_NEEDS_SYNC + " INTEGER NOT NULL DEFAULT 0, " +
                COL_SCAN_SYNC_STATE + " INTEGER NOT NULL DEFAULT 0, " +
                COL_SCAN_LAST_SYNC_AT + " INTEGER NOT NULL DEFAULT 0" +
                ")";
        db.execSQL(createScansTable);

        // Create users table
        String createUsersTable = "CREATE TABLE " + TABLE_USERS + " (" +
                COLUMN_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_FULL_NAME + " TEXT NOT NULL, " +
                COLUMN_EMAIL + " TEXT UNIQUE NOT NULL, " +
                COLUMN_PASSWORD + " TEXT NOT NULL, " +
                COLUMN_CREATED_AT + " TEXT NOT NULL, " +
                COLUMN_ROLE + " TEXT NOT NULL DEFAULT '" + UserRoles.USER + "'" +
                ")";
        db.execSQL(createUsersTable);

        db.execSQL(buildCreateHistoricalTable());
        db.execSQL(buildCreatePendingCapturesTable());
    }

    private String buildCreatePendingCapturesTable() {
        return "CREATE TABLE IF NOT EXISTS " + TABLE_PENDING_CAPTURES + " (" +
                COL_PC_LOCAL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_PC_DOC_ID + " TEXT NOT NULL, " +
                COL_PC_OWNER_UID + " TEXT NOT NULL, " +
                COL_PC_PHOTO_PATH + " TEXT, " +
                COL_PC_COMMON + " TEXT NOT NULL, " +
                COL_PC_SCI + " TEXT, " +
                COL_PC_DESC + " TEXT, " +
                COL_PC_LAT + " REAL, " +
                COL_PC_LNG + " REAL, " +
                COL_PC_NOTES + " TEXT, " +
                COL_PC_OBSERVED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                COL_PC_TIME_ARRIVAL + " TEXT, " +
                COL_PC_MODE_OBS + " TEXT, " +
                COL_PC_START_TIME + " TEXT, " +
                COL_PC_END_TIME + " TEXT, " +
                COL_PC_CREATED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                COL_PC_UPDATED_AT + " INTEGER NOT NULL DEFAULT 0, " +
                COL_PC_SYNC_STATE + " INTEGER NOT NULL DEFAULT 0, " +
                COL_PC_LAST_ERROR + " TEXT" +
                ")";
    }

    private String buildCreateHistoricalTable() {
        return "CREATE TABLE IF NOT EXISTS " + TABLE_HISTORICAL + " (" +
                COL_HIST_ID          + " TEXT PRIMARY KEY, " +
                COL_HIST_SPECIES_KEY + " TEXT NOT NULL, " +
                COL_HIST_LAT         + " REAL NOT NULL, " +
                COL_HIST_LNG         + " REAL NOT NULL, " +
                COL_HIST_YEAR        + " TEXT, " +
                COL_HIST_SEMESTER    + " TEXT, " +
                COL_HIST_STATION     + " TEXT, " +
                COL_HIST_TIME_ARRIVAL + " TEXT, " +
                COL_HIST_MODE_OBS    + " TEXT, " +
                COL_HIST_COUNT       + " INTEGER, " +
                COL_HIST_SITE        + " TEXT, " +
                COL_HIST_BARANGAY    + " TEXT, " +
                COL_HIST_ELEVATION   + " TEXT, " +
                COL_HIST_NOTES       + " TEXT, " +
                COL_HIST_SOURCE      + " TEXT, " +
                COL_HIST_UPDATED_AT  + " INTEGER NOT NULL DEFAULT 0, " +
                COL_HIST_DELETED     + " INTEGER NOT NULL DEFAULT 0" +
                ")";
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // Create users table for version 2
            String createUsersTable = "CREATE TABLE IF NOT EXISTS " + TABLE_USERS + " (" +
                    COLUMN_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_FULL_NAME + " TEXT NOT NULL, " +
                    COLUMN_EMAIL + " TEXT UNIQUE NOT NULL, " +
                    COLUMN_PASSWORD + " TEXT NOT NULL, " +
                    COLUMN_CREATED_AT + " TEXT NOT NULL, " +
                    COLUMN_ROLE + " TEXT NOT NULL DEFAULT '" + UserRoles.USER + "'" +
                    ")";
            db.execSQL(createUsersTable);
        }
        if (oldVersion < 3) {
            // Add location columns to scans table for version 3
            try {
                db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COLUMN_LATITUDE + " REAL");
                db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COLUMN_LONGITUDE + " REAL");
            } catch (Exception e) {
                // Columns might already exist, ignore
            }
        }
        if (oldVersion < 4) {
            try {
                db.execSQL("ALTER TABLE " + TABLE_USERS + " ADD COLUMN " + COLUMN_ROLE
                        + " TEXT NOT NULL DEFAULT '" + UserRoles.USER + "'");
            } catch (Exception ignored) {
                // Column might already exist, ignore
            }
            ensureAdminUserExists(db);
        }
        if (oldVersion < 5) {
            db.execSQL(buildCreateHistoricalTable());
        }
        if (oldVersion < 6) {
            // Add cloud-backup metadata columns to scans.
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_CLOUD_ID + " TEXT"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_USER_UID + " TEXT"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_UPDATED_AT + " INTEGER NOT NULL DEFAULT 0"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_DELETED + " INTEGER NOT NULL DEFAULT 0"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_NEEDS_SYNC + " INTEGER NOT NULL DEFAULT 0"); } catch (Exception ignored) {}
        }
        if (oldVersion < 7) {
            try { db.execSQL("ALTER TABLE " + TABLE_HISTORICAL + " ADD COLUMN " + COL_HIST_TIME_ARRIVAL + " TEXT"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE " + TABLE_HISTORICAL + " ADD COLUMN " + COL_HIST_MODE_OBS + " TEXT"); } catch (Exception ignored) {}
        }
        if (oldVersion < 8) {
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_SYNC_STATE + " INTEGER NOT NULL DEFAULT 0"); } catch (Exception ignored) {}
            try { db.execSQL("ALTER TABLE " + TABLE_SCANS + " ADD COLUMN " + COL_SCAN_LAST_SYNC_AT + " INTEGER NOT NULL DEFAULT 0"); } catch (Exception ignored) {}
        }
        if (oldVersion < 9) {
            try { db.execSQL(buildCreatePendingCapturesTable()); } catch (Exception ignored) {}
        }
    }

    // ---- pending captures (offline queue) ----

    public static final class PendingCaptureRow {
        public final int localId;
        public final String docId;
        public final String ownerUid;
        public final String photoPath;
        public final String commonName;
        public final String scientificName;
        public final String description;
        public final Double latitude;
        public final Double longitude;
        public final String notes;
        public final long observedAt;
        public final String timeOfArrival;
        public final String modeOfObservation;
        public final String startTime;
        public final String endTime;
        public final long createdAt;
        public final long updatedAt;
        public final int syncState;
        public final String lastError;

        public PendingCaptureRow(int localId,
                                 String docId,
                                 String ownerUid,
                                 String photoPath,
                                 String commonName,
                                 String scientificName,
                                 String description,
                                 Double latitude,
                                 Double longitude,
                                 String notes,
                                 long observedAt,
                                 String timeOfArrival,
                                 String modeOfObservation,
                                 String startTime,
                                 String endTime,
                                 long createdAt,
                                 long updatedAt,
                                 int syncState,
                                 String lastError) {
            this.localId = localId;
            this.docId = docId;
            this.ownerUid = ownerUid;
            this.photoPath = photoPath;
            this.commonName = commonName;
            this.scientificName = scientificName;
            this.description = description;
            this.latitude = latitude;
            this.longitude = longitude;
            this.notes = notes;
            this.observedAt = observedAt;
            this.timeOfArrival = timeOfArrival;
            this.modeOfObservation = modeOfObservation;
            this.startTime = startTime;
            this.endTime = endTime;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.syncState = syncState;
            this.lastError = lastError;
        }
    }

    public long insertPendingCapture(String docId,
                                    String ownerUid,
                                    String photoPath,
                                    String commonName,
                                    String scientificName,
                                    String description,
                                    Double lat,
                                    Double lng,
                                    String notes,
                                    long observedAtMillis,
                                    String timeOfArrival,
                                    String modeOfObservation,
                                    String startTime,
                                    String endTime) {
        long now = System.currentTimeMillis();
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_PC_DOC_ID, docId);
        v.put(COL_PC_OWNER_UID, ownerUid);
        v.put(COL_PC_PHOTO_PATH, photoPath);
        v.put(COL_PC_COMMON, commonName);
        v.put(COL_PC_SCI, scientificName);
        v.put(COL_PC_DESC, description);
        v.put(COL_PC_LAT, lat);
        v.put(COL_PC_LNG, lng);
        v.put(COL_PC_NOTES, notes);
        v.put(COL_PC_OBSERVED_AT, observedAtMillis);
        v.put(COL_PC_TIME_ARRIVAL, timeOfArrival);
        v.put(COL_PC_MODE_OBS, modeOfObservation);
        v.put(COL_PC_START_TIME, startTime);
        v.put(COL_PC_END_TIME, endTime);
        v.put(COL_PC_CREATED_AT, now);
        v.put(COL_PC_UPDATED_AT, now);
        v.put(COL_PC_SYNC_STATE, CAPTURE_SYNC_PENDING);
        v.put(COL_PC_LAST_ERROR, "");
        long id = db.insert(TABLE_PENDING_CAPTURES, null, v);
        db.close();
        return id;
    }

    public List<PendingCaptureRow> listPendingCapturesForUser(String ownerUid) {
        List<PendingCaptureRow> out = new ArrayList<>();
        if (ownerUid == null || ownerUid.trim().isEmpty()) return out;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.query(
                TABLE_PENDING_CAPTURES,
                null,
                COL_PC_OWNER_UID + "=? AND " + COL_PC_SYNC_STATE + "!=" + CAPTURE_SYNC_SYNCED,
                new String[]{ownerUid.trim()},
                null,
                null,
                COL_PC_UPDATED_AT + " DESC"
        );
        if (c.moveToFirst()) {
            do {
                int localId = c.getInt(c.getColumnIndexOrThrow(COL_PC_LOCAL_ID));
                String docId = c.getString(c.getColumnIndexOrThrow(COL_PC_DOC_ID));
                String uid = c.getString(c.getColumnIndexOrThrow(COL_PC_OWNER_UID));
                String photoPath = c.getString(c.getColumnIndexOrThrow(COL_PC_PHOTO_PATH));
                String common = c.getString(c.getColumnIndexOrThrow(COL_PC_COMMON));
                String sci = c.getString(c.getColumnIndexOrThrow(COL_PC_SCI));
                String desc = c.getString(c.getColumnIndexOrThrow(COL_PC_DESC));
                int latIdx = c.getColumnIndex(COL_PC_LAT);
                int lngIdx = c.getColumnIndex(COL_PC_LNG);
                Double lat = latIdx >= 0 && !c.isNull(latIdx) ? c.getDouble(latIdx) : null;
                Double lng = lngIdx >= 0 && !c.isNull(lngIdx) ? c.getDouble(lngIdx) : null;
                String notes = c.getString(c.getColumnIndexOrThrow(COL_PC_NOTES));
                long observedAt = c.getLong(c.getColumnIndexOrThrow(COL_PC_OBSERVED_AT));
                String toa = c.getString(c.getColumnIndexOrThrow(COL_PC_TIME_ARRIVAL));
                String mode = c.getString(c.getColumnIndexOrThrow(COL_PC_MODE_OBS));
                String st = c.getString(c.getColumnIndexOrThrow(COL_PC_START_TIME));
                String et = c.getString(c.getColumnIndexOrThrow(COL_PC_END_TIME));
                long createdAt = c.getLong(c.getColumnIndexOrThrow(COL_PC_CREATED_AT));
                long updatedAt = c.getLong(c.getColumnIndexOrThrow(COL_PC_UPDATED_AT));
                int syncState = c.getInt(c.getColumnIndexOrThrow(COL_PC_SYNC_STATE));
                String lastError = c.getString(c.getColumnIndexOrThrow(COL_PC_LAST_ERROR));
                out.add(new PendingCaptureRow(localId, docId, uid, photoPath, common, sci, desc, lat, lng,
                        notes, observedAt, toa, mode, st, et, createdAt, updatedAt, syncState, lastError));
            } while (c.moveToNext());
        }
        c.close();
        db.close();
        return out;
    }

    public void setPendingCaptureSyncState(int localId, int state, String lastError) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_PC_SYNC_STATE, state);
        v.put(COL_PC_UPDATED_AT, System.currentTimeMillis());
        v.put(COL_PC_LAST_ERROR, lastError != null ? lastError : "");
        db.update(TABLE_PENDING_CAPTURES, v, COL_PC_LOCAL_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
    }

    /** User-triggered retry: row becomes eligible for {@link OfflineCapturesRepository#syncBestEffort} again. */
    public void resetPendingCaptureForRetry(int localId) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_PC_SYNC_STATE, CAPTURE_SYNC_PENDING);
        v.put(COL_PC_UPDATED_AT, System.currentTimeMillis());
        v.put(COL_PC_LAST_ERROR, "");
        db.update(TABLE_PENDING_CAPTURES, v, COL_PC_LOCAL_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
    }

    /**
     * Update fields for a queued offline capture. Does not change {@code docId}, owner, photo path, or
     * {@code createdAt}. Resets sync state to pending so {@link OfflineCapturesRepository} can upload again.
     */
    public void updatePendingCapture(int localId,
                                     String commonName,
                                     String scientificName,
                                     String description,
                                     Double lat,
                                     Double lng,
                                     String notes,
                                     long observedAtMillis,
                                     String timeOfArrival,
                                     String modeOfObservation,
                                     String startTime,
                                     String endTime) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_PC_COMMON, commonName != null ? commonName : "");
        v.put(COL_PC_SCI, scientificName != null ? scientificName : "");
        v.put(COL_PC_DESC, description != null ? description : "");
        v.put(COL_PC_LAT, lat);
        v.put(COL_PC_LNG, lng);
        v.put(COL_PC_NOTES, notes);
        v.put(COL_PC_OBSERVED_AT, observedAtMillis);
        v.put(COL_PC_TIME_ARRIVAL, timeOfArrival);
        v.put(COL_PC_MODE_OBS, modeOfObservation);
        v.put(COL_PC_START_TIME, startTime);
        v.put(COL_PC_END_TIME, endTime);
        v.put(COL_PC_UPDATED_AT, System.currentTimeMillis());
        v.put(COL_PC_SYNC_STATE, CAPTURE_SYNC_PENDING);
        v.put(COL_PC_LAST_ERROR, "");
        db.update(TABLE_PENDING_CAPTURES, v, COL_PC_LOCAL_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
    }

    public void deletePendingCapture(int localId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_PENDING_CAPTURES, COL_PC_LOCAL_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
    }

    // Insert a new scan
    public long insertScan(String imagePath, String speciesName, String notes) {
        return insertScan(imagePath, speciesName, notes, null, null);
    }

    // Insert a new scan with location
    public long insertScan(String imagePath, String speciesName, String notes, Double latitude, Double longitude) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_IMAGE_PATH, imagePath);
        values.put(COLUMN_SPECIES_NAME, speciesName != null ? speciesName : "Unknown");
        values.put(COLUMN_SCAN_DATE, String.valueOf(System.currentTimeMillis()));
        values.put(COLUMN_NOTES, notes);
        // Mark as changed locally; repository will attach user uid and push to cloud when possible.
        values.put(COL_SCAN_UPDATED_AT, System.currentTimeMillis());
        values.put(COL_SCAN_NEEDS_SYNC, 1);
        values.put(COL_SCAN_SYNC_STATE, SCAN_SYNC_PENDING);
        values.put(COL_SCAN_LAST_SYNC_AT, 0);
        values.put(COL_SCAN_DELETED, 0);
        if (latitude != null) {
            values.put(COLUMN_LATITUDE, latitude);
        }
        if (longitude != null) {
            values.put(COLUMN_LONGITUDE, longitude);
        }
        
        long id = db.insert(TABLE_SCANS, null, values);
        db.close();
        return id;
    }

    // Get all scans
    public List<ScanItem> getAllScans() {
        List<ScanItem> scanList = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_SCANS, null, null, null, null, null, COLUMN_SCAN_DATE + " DESC");
        
        if (cursor.moveToFirst()) {
            do {
                int idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID);
                int imagePathIndex = cursor.getColumnIndexOrThrow(COLUMN_IMAGE_PATH);
                int speciesNameIndex = cursor.getColumnIndexOrThrow(COLUMN_SPECIES_NAME);
                int scanDateIndex = cursor.getColumnIndexOrThrow(COLUMN_SCAN_DATE);
                int notesIndex = cursor.getColumnIndexOrThrow(COLUMN_NOTES);
                
                int latitudeIndex = cursor.getColumnIndex(COLUMN_LATITUDE);
                int longitudeIndex = cursor.getColumnIndex(COLUMN_LONGITUDE);
                
                Double latitude = latitudeIndex >= 0 && !cursor.isNull(latitudeIndex) 
                    ? cursor.getDouble(latitudeIndex) : null;
                Double longitude = longitudeIndex >= 0 && !cursor.isNull(longitudeIndex) 
                    ? cursor.getDouble(longitudeIndex) : null;
                
                int syncState = SCAN_SYNC_PENDING;
                long lastSyncAt = 0L;
                int syncStateIndex = cursor.getColumnIndex(COL_SCAN_SYNC_STATE);
                int lastSyncIndex = cursor.getColumnIndex(COL_SCAN_LAST_SYNC_AT);
                if (syncStateIndex >= 0 && !cursor.isNull(syncStateIndex)) syncState = cursor.getInt(syncStateIndex);
                if (lastSyncIndex >= 0 && !cursor.isNull(lastSyncIndex)) lastSyncAt = cursor.getLong(lastSyncIndex);

                ScanItem scan = new ScanItem(
                    cursor.getInt(idIndex),
                    cursor.getString(imagePathIndex),
                    cursor.getString(speciesNameIndex),
                    cursor.getString(scanDateIndex),
                    cursor.getString(notesIndex),
                    latitude,
                    longitude,
                    syncState,
                    lastSyncAt
                );
                scanList.add(scan);
            } while (cursor.moveToNext());
        }
        cursor.close();
        db.close();
        return scanList;
    }

    // Get a single scan by ID
    public ScanItem getScan(int id) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_SCANS, null, COLUMN_ID + "=?", 
                new String[]{String.valueOf(id)}, null, null, null);
        
        ScanItem scan = null;
        if (cursor.moveToFirst()) {
            int latitudeIndex = cursor.getColumnIndex(COLUMN_LATITUDE);
            int longitudeIndex = cursor.getColumnIndex(COLUMN_LONGITUDE);
            
            Double latitude = latitudeIndex >= 0 && !cursor.isNull(latitudeIndex) 
                ? cursor.getDouble(latitudeIndex) : null;
            Double longitude = longitudeIndex >= 0 && !cursor.isNull(longitudeIndex) 
                ? cursor.getDouble(longitudeIndex) : null;
            
            scan = new ScanItem(
                cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_IMAGE_PATH)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_SPECIES_NAME)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_SCAN_DATE)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NOTES)),
                latitude,
                longitude
            );
        }
        cursor.close();
        db.close();
        return scan;
    }

    // Delete a scan
    public void deleteScan(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_SCANS, COLUMN_ID + "=?", new String[]{String.valueOf(id)});
        db.close();
    }

    /** Firestore document id for this row, if ever synced (e.g. {@code scan_12}). */
    public String getScanCloudId(int localId) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.query(TABLE_SCANS, new String[]{COL_SCAN_CLOUD_ID}, COLUMN_ID + "=?",
                new String[]{String.valueOf(localId)}, null, null, null);
        String out = null;
        if (c.moveToFirst()) {
            int idx = c.getColumnIndex(COL_SCAN_CLOUD_ID);
            if (idx >= 0 && !c.isNull(idx)) {
                String s = c.getString(idx);
                if (s != null && !s.trim().isEmpty()) out = s.trim();
            }
        }
        c.close();
        db.close();
        return out;
    }

    /** Firebase uid attached to this row (after login / sync). */
    public String getScanOwnerUid(int localId) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.query(TABLE_SCANS, new String[]{COL_SCAN_USER_UID}, COLUMN_ID + "=?",
                new String[]{String.valueOf(localId)}, null, null, null);
        String out = null;
        if (c.moveToFirst()) {
            int idx = c.getColumnIndex(COL_SCAN_USER_UID);
            if (idx >= 0 && !c.isNull(idx)) {
                String s = c.getString(idx);
                if (s != null && !s.trim().isEmpty()) out = s.trim();
            }
        }
        c.close();
        db.close();
        return out;
    }

    /** Attach this scan row to a Firebase user and mark it for sync. */
    public void setScanOwnerAndNeedsSync(int localId, String userUid) {
        if (userUid == null || userUid.trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_SCAN_USER_UID, userUid.trim());
        values.put(COL_SCAN_NEEDS_SYNC, 1);
        values.put(COL_SCAN_SYNC_STATE, SCAN_SYNC_PENDING);
        values.put(COL_SCAN_UPDATED_AT, System.currentTimeMillis());
        db.update(TABLE_SCANS, values, COLUMN_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
    }

    /** Assign a cloud id to a local scan row. */
    public void setScanCloudId(int localId, String cloudId) {
        if (cloudId == null || cloudId.trim().isEmpty()) return;
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_SCAN_CLOUD_ID, cloudId.trim());
        values.put(COL_SCAN_NEEDS_SYNC, 0);
        values.put(COL_SCAN_SYNC_STATE, SCAN_SYNC_SYNCED);
        values.put(COL_SCAN_LAST_SYNC_AT, System.currentTimeMillis());
        values.put(COL_SCAN_UPDATED_AT, System.currentTimeMillis());
        db.update(TABLE_SCANS, values, COLUMN_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
        try { SyncStatusPrefs.setLastScanSyncNow(appContext); } catch (Exception ignored) {}
    }

    /** Update upload status for a scan row (for UI). */
    public void setScanSyncState(int localId, int syncState) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_SCAN_SYNC_STATE, syncState);
        values.put(COL_SCAN_UPDATED_AT, System.currentTimeMillis());
        db.update(TABLE_SCANS, values, COLUMN_ID + "=?", new String[]{String.valueOf(localId)});
        db.close();
    }

    /** Return scans that still need uploading for the given user. */
    public List<ScanItem> getPendingScansForUser(String userUid) {
        List<ScanItem> out = new ArrayList<>();
        if (userUid == null || userUid.trim().isEmpty()) return out;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_SCANS,
                null,
                COL_SCAN_USER_UID + "=? AND " + COL_SCAN_NEEDS_SYNC + "=1 AND " + COL_SCAN_DELETED + "=0",
                new String[]{userUid.trim()},
                null,
                null,
                COL_SCAN_UPDATED_AT + " ASC"
        );
        if (cursor.moveToFirst()) {
            do {
                int idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID);
                int imagePathIndex = cursor.getColumnIndexOrThrow(COLUMN_IMAGE_PATH);
                int speciesNameIndex = cursor.getColumnIndexOrThrow(COLUMN_SPECIES_NAME);
                int scanDateIndex = cursor.getColumnIndexOrThrow(COLUMN_SCAN_DATE);
                int notesIndex = cursor.getColumnIndexOrThrow(COLUMN_NOTES);
                int latitudeIndex = cursor.getColumnIndex(COLUMN_LATITUDE);
                int longitudeIndex = cursor.getColumnIndex(COLUMN_LONGITUDE);
                Double latitude = latitudeIndex >= 0 && !cursor.isNull(latitudeIndex) ? cursor.getDouble(latitudeIndex) : null;
                Double longitude = longitudeIndex >= 0 && !cursor.isNull(longitudeIndex) ? cursor.getDouble(longitudeIndex) : null;
                out.add(new ScanItem(
                        cursor.getInt(idIndex),
                        cursor.getString(imagePathIndex),
                        cursor.getString(speciesNameIndex),
                        cursor.getString(scanDateIndex),
                        cursor.getString(notesIndex),
                        latitude,
                        longitude,
                        SCAN_SYNC_PENDING,
                        0L
                ));
            } while (cursor.moveToNext());
        }
        cursor.close();
        db.close();
        return out;
    }

    /** Look up a local scan row id by cloud id. Returns -1 if not found. */
    public int findLocalScanIdByCloudId(String userUid, String cloudId) {
        if (userUid == null || userUid.trim().isEmpty() || cloudId == null || cloudId.trim().isEmpty()) return -1;
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_SCANS,
                new String[]{COLUMN_ID},
                COL_SCAN_USER_UID + "=? AND " + COL_SCAN_CLOUD_ID + "=?",
                new String[]{userUid.trim(), cloudId.trim()},
                null,
                null,
                null
        );
        int id = -1;
        if (cursor.moveToFirst()) {
            id = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_ID));
        }
        cursor.close();
        db.close();
        return id;
    }

    /**
     * Insert or update a scan row from the cloud.
     * <p>
     * For an existing local row, never clears {@code image_path}: if the cloud doc has no
     * {@code photoUrl}, the user's local file / URL is kept. (Previously we always wrote ""
     * which removed thumbnails right after sync.)
     */
    public void upsertScanFromCloud(String userUid,
                                    String cloudId,
                                    String speciesName,
                                    String scanDateMillis,
                                    String notes,
                                    Double latitude,
                                    Double longitude,
                                    long updatedAtMillis,
                                    @Nullable String photoUrlFromCloud) {
        if (userUid == null || userUid.trim().isEmpty() || cloudId == null || cloudId.trim().isEmpty()) return;
        int existingId = findLocalScanIdByCloudId(userUid, cloudId);
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_SCAN_USER_UID, userUid.trim());
        values.put(COL_SCAN_CLOUD_ID, cloudId.trim());
        values.put(COLUMN_SPECIES_NAME, speciesName != null ? speciesName : "Unknown");
        values.put(COLUMN_SCAN_DATE, scanDateMillis != null ? scanDateMillis : String.valueOf(System.currentTimeMillis()));
        values.put(COLUMN_NOTES, notes);
        values.put(COLUMN_LATITUDE, latitude);
        values.put(COLUMN_LONGITUDE, longitude);
        values.put(COL_SCAN_UPDATED_AT, updatedAtMillis);
        values.put(COL_SCAN_NEEDS_SYNC, 0);
        values.put(COL_SCAN_DELETED, 0);
        values.put(COL_SCAN_SYNC_STATE, SCAN_SYNC_SYNCED);

        String url = photoUrlFromCloud != null ? photoUrlFromCloud.trim() : "";
        if (existingId >= 0) {
            if (!url.isEmpty()) {
                values.put(COLUMN_IMAGE_PATH, url);
            }
            db.update(TABLE_SCANS, values, COLUMN_ID + "=?", new String[]{String.valueOf(existingId)});
        } else {
            values.put(COLUMN_IMAGE_PATH, url.isEmpty() ? "" : url);
            db.insert(TABLE_SCANS, null, values);
        }
        db.close();
    }

    // Update scan
    public void updateScan(int id, String imagePath, String speciesName, String notes) {
        updateScan(id, imagePath, speciesName, notes, null, null);
    }

    // Update scan with location
    public void updateScan(int id, String imagePath, String speciesName, String notes, Double latitude, Double longitude) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        if (imagePath != null) {
            values.put(COLUMN_IMAGE_PATH, imagePath);
        }
        values.put(COLUMN_SPECIES_NAME, speciesName);
        values.put(COLUMN_NOTES, notes);
        if (latitude != null) {
            values.put(COLUMN_LATITUDE, latitude);
        }
        if (longitude != null) {
            values.put(COLUMN_LONGITUDE, longitude);
        }
        db.update(TABLE_SCANS, values, COLUMN_ID + "=?", new String[]{String.valueOf(id)});
        db.close();
    }
    
    // Update scan without image (backward compatibility)
    public void updateScan(int id, String speciesName, String notes) {
        updateScan(id, null, speciesName, notes);
    }

    // ========== USER METHODS ==========

    // Insert a new user (registration)
    public long insertUser(String fullName, String email, String password) {
        return insertUser(fullName, email, password, UserRoles.USER);
    }

    public long insertUser(String fullName, String email, String password, String role) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_FULL_NAME, fullName);
        values.put(COLUMN_EMAIL, email);
        values.put(COLUMN_PASSWORD, password);
        values.put(COLUMN_CREATED_AT, String.valueOf(System.currentTimeMillis()));
        values.put(COLUMN_ROLE, UserRoles.normalize(role));
        
        long id = db.insert(TABLE_USERS, null, values);
        db.close();
        return id;
    }

    public long upsertUser(String fullName, String email, String password, String role) {
        SQLiteDatabase db = this.getWritableDatabase();
        long id = upsertUser(db, fullName, email, password, role);
        db.close();
        return id;
    }

    // Check if email already exists
    public boolean emailExists(String email) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS, null, COLUMN_EMAIL + "=?", 
                new String[]{email}, null, null, null);
        
        boolean exists = cursor.getCount() > 0;
        cursor.close();
        db.close();
        return exists;
    }

    // Authenticate user (login)
    public User authenticateUser(String email, String password) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS, null, 
                COLUMN_EMAIL + "=? AND " + COLUMN_PASSWORD + "=?", 
                new String[]{email, password}, null, null, null);
        
        User user = null;
        if (cursor.moveToFirst()) {
            int roleIndex = cursor.getColumnIndex(COLUMN_ROLE);
            user = new User(
                cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_USER_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_FULL_NAME)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EMAIL)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PASSWORD)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)),
                roleIndex >= 0 ? cursor.getString(roleIndex) : UserRoles.USER
            );
        }
        cursor.close();
        db.close();
        return user;
    }

    // Get user by email
    public User getUserByEmail(String email) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS, null, COLUMN_EMAIL + "=?", 
                new String[]{email}, null, null, null);
        
        User user = null;
        if (cursor.moveToFirst()) {
            int roleIndex = cursor.getColumnIndex(COLUMN_ROLE);
            user = new User(
                cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_USER_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_FULL_NAME)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EMAIL)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PASSWORD)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)),
                roleIndex >= 0 ? cursor.getString(roleIndex) : UserRoles.USER
            );
        }
        cursor.close();
        db.close();
        return user;
    }

    private long upsertUser(SQLiteDatabase db, String fullName, String email, String password, String role) {
        Cursor cursor = db.query(
                TABLE_USERS,
                new String[]{COLUMN_USER_ID},
                COLUMN_EMAIL + "=?",
                new String[]{email},
                null,
                null,
                null
        );

        ContentValues values = new ContentValues();
        values.put(COLUMN_FULL_NAME, fullName);
        values.put(COLUMN_EMAIL, email);
        values.put(COLUMN_ROLE, UserRoles.normalize(role));
        if (password != null) {
            values.put(COLUMN_PASSWORD, password);
        }

        long resultId;
        if (cursor.moveToFirst()) {
            int userId = cursor.getInt(0);
            db.update(
                    TABLE_USERS,
                    values,
                    COLUMN_USER_ID + "=?",
                    new String[]{String.valueOf(userId)}
            );
            resultId = userId;
        } else {
            values.put(COLUMN_CREATED_AT, String.valueOf(System.currentTimeMillis()));
            if (!values.containsKey(COLUMN_PASSWORD)) {
                values.put(COLUMN_PASSWORD, "");
            }
            resultId = db.insert(TABLE_USERS, null, values);
        }

        cursor.close();
        return resultId;
    }

    public int getUserCount() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_USERS, null);
        int count = 0;
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0);
        }
        cursor.close();
        db.close();
        return count;
    }

    public java.util.List<User> getAllUsers() {
        java.util.List<User> users = new java.util.ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(
                TABLE_USERS,
                null,
                null,
                null,
                null,
                null,
                COLUMN_CREATED_AT + " DESC"
        );

        if (cursor.moveToFirst()) {
            do {
                int roleIndex = cursor.getColumnIndex(COLUMN_ROLE);
                users.add(new User(
                        cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_USER_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_FULL_NAME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EMAIL)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PASSWORD)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)),
                        roleIndex >= 0 ? cursor.getString(roleIndex) : UserRoles.USER
                ));
            } while (cursor.moveToNext());
        }

        cursor.close();
        db.close();
        return users;
    }

    // ========== HISTORICAL RECORDS ==========

    /** Upsert a historical record (insert or update). */
    public void upsertHistoricalRecord(BmsHistoricalRecord r) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_HIST_ID, r.getRecordId());
        v.put(COL_HIST_SPECIES_KEY, r.getSpeciesKey() != null ? r.getSpeciesKey().trim().toLowerCase() : "");
        v.put(COL_HIST_LAT, r.getLatitude());
        v.put(COL_HIST_LNG, r.getLongitude());
        v.put(COL_HIST_YEAR, r.getYear());
        v.put(COL_HIST_SEMESTER, r.getSemester());
        v.put(COL_HIST_STATION, r.getStation());
        v.put(COL_HIST_TIME_ARRIVAL, r.getTimeOfArrival());
        v.put(COL_HIST_MODE_OBS, r.getModeOfObservation());
        if (r.getCount() != null) v.put(COL_HIST_COUNT, r.getCount());
        v.put(COL_HIST_SITE, r.getSite());
        v.put(COL_HIST_BARANGAY, r.getBarangay());
        v.put(COL_HIST_ELEVATION, r.getElevationMasl());
        v.put(COL_HIST_NOTES, r.getNotes());
        v.put(COL_HIST_SOURCE, r.getSourceLabel());
        v.put(COL_HIST_UPDATED_AT, System.currentTimeMillis());
        v.put(COL_HIST_DELETED, 0);
        db.insertWithOnConflict(TABLE_HISTORICAL, null, v, SQLiteDatabase.CONFLICT_REPLACE);
        db.close();
    }

    public void deleteHistoricalRecord(String recordId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_HISTORICAL, COL_HIST_ID + "=?", new String[]{recordId});
        db.close();
    }

    /** All local historical record IDs (including soft-deleted). Used for cloud-sync reconciliation. */
    public java.util.Set<String> getAllHistoricalRecordIds() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.query(TABLE_HISTORICAL, new String[]{COL_HIST_ID},
                null, null, null, null, null);
        if (c.moveToFirst()) {
            do {
                ids.add(c.getString(0));
            } while (c.moveToNext());
        }
        c.close();
        db.close();
        return ids;
    }

    public List<BmsHistoricalRecord> getAllHistoricalRecords() {
        List<BmsHistoricalRecord> out = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.query(TABLE_HISTORICAL, null,
                COL_HIST_DELETED + "=0",
                null, null, null,
                COL_HIST_UPDATED_AT + " DESC, " + COL_HIST_YEAR + " DESC");
        if (c.moveToFirst()) {
            do {
                Integer count = null;
                int countIdx = c.getColumnIndex(COL_HIST_COUNT);
                if (countIdx >= 0 && !c.isNull(countIdx)) count = c.getInt(countIdx);

                String source = c.getString(c.getColumnIndexOrThrow(COL_HIST_SOURCE));
                if (source == null) source = "PAMB / BMS";

                int timeArrIdx = c.getColumnIndex(COL_HIST_TIME_ARRIVAL);
                int modeIdx = c.getColumnIndex(COL_HIST_MODE_OBS);
                String timeArrival = timeArrIdx >= 0 && !c.isNull(timeArrIdx) ? c.getString(timeArrIdx) : null;
                String modeObs = modeIdx >= 0 && !c.isNull(modeIdx) ? c.getString(modeIdx) : null;

                out.add(new BmsHistoricalRecord(
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_ID)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_SPECIES_KEY)),
                        c.getDouble(c.getColumnIndexOrThrow(COL_HIST_LAT)),
                        c.getDouble(c.getColumnIndexOrThrow(COL_HIST_LNG)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_YEAR)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_SEMESTER)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_STATION)),
                        timeArrival,
                        modeObs,
                        count,
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_SITE)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_BARANGAY)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_ELEVATION)),
                        c.getString(c.getColumnIndexOrThrow(COL_HIST_NOTES)),
                        source
                ));
            } while (c.moveToNext());
        }
        c.close();
        db.close();
        return out;
    }

    public int getHistoricalRecordCount() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_HISTORICAL + " WHERE " + COL_HIST_DELETED + "=0",
                null);
        int n = 0;
        if (c.moveToFirst()) n = c.getInt(0);
        c.close();
        db.close();
        return n;
    }

    public boolean updateUserRole(int userId, String role) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ROLE, UserRoles.normalize(role));
        int rows = db.update(
                TABLE_USERS,
                values,
                COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(userId)}
        );
        db.close();
        return rows > 0;
    }

    public void ensureAdminUserExists() {
        SQLiteDatabase db = this.getWritableDatabase();
        ensureAdminUserExists(db);
        db.close();
    }

    private void ensureAdminUserExists(SQLiteDatabase db) {
        // Intentionally no-op.
        //
        // Older versions auto-promoted the first/oldest local user to admin.
        // This app now uses a single reserved admin account (admin/admin alias)
        // and all other accounts remain normal users.
    }
}