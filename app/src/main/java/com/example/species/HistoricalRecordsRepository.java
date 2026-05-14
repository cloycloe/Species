package com.example.species;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Single source of truth for BMS / PAMB historical records.
 *
 * Layers:
 *   - Firestore (cloud, shared across all users) — admins write here.
 *   - SQLite   (local cache) — everyone reads from here. Works offline.
 *
 * All app screens (map, analytics, mini-map) should call {@link #getAll(Context)}
 * which hits SQLite.  Call {@link #syncFromCloud(Context, SyncCallback)} on app
 * start / admin screen open to pull the latest records.
 */
public final class HistoricalRecordsRepository {

    private static final String TAG = "HistoricalRepo";
    private static final String PREFS = "species_prefs";
    private static final String KEY_SEEDED = "historical_seeded";
    private static final String FIRESTORE_COLLECTION = "historical_records";

    public interface SyncCallback {
        void onSuccess(int recordsSynced);
        void onError(String message);
    }

    public interface WriteCallback {
        void onSuccess();
        void onError(String message);
    }

    private HistoricalRecordsRepository() {}

    // -------- READ (local, offline-safe) --------

    public static List<BmsHistoricalRecord> getAll(Context context) {
        ensureSeeded(context);
        return new DatabaseHelper(context).getAllHistoricalRecords();
    }

    public static int getLocalCount(Context context) {
        return new DatabaseHelper(context).getHistoricalRecordCount();
    }

    // -------- SEED (first run only) --------

    /** Historical data is now Firestore-backed only (no bundled seed). */
    public static synchronized void ensureSeeded(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SEEDED, false)) {
            return;
        }
        prefs.edit().putBoolean(KEY_SEEDED, true).apply();
    }

    // -------- CLOUD SYNC --------

    /**
     * Pulls all records from Firestore and upserts them into SQLite.
     * Call this on app start (when online) and whenever the admin opens the manager screen.
     */
    public static void syncFromCloud(Context context, @Nullable SyncCallback cb) {
        if (!FirebaseAvailability.isConfigured(context)) {
            if (cb != null) cb.onError("Firebase not configured");
            return;
        }
        if (!NetworkAvailability.isOnline(context)) {
            if (cb != null) cb.onError("Offline");
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(FIRESTORE_COLLECTION)
                .get()
                .addOnSuccessListener(snapshot -> {
                    DatabaseHelper db = new DatabaseHelper(context);

                    // 1) Collect the IDs Firestore still has.
                    Set<String> cloudIds = new HashSet<>();
                    int upserts = 0;
                    for (QueryDocumentSnapshot doc : snapshot) {
                        BmsHistoricalRecord r = fromDocument(doc);
                        if (r != null) {
                            db.upsertHistoricalRecord(r);
                            cloudIds.add(r.getRecordId());
                            upserts++;
                        }
                    }

                    // 2) Prune locally whatever Firestore no longer has.
                    Set<String> protectedIds = new HashSet<>();
                    int removed = 0;
                    for (String localId : db.getAllHistoricalRecordIds()) {
                        if (!cloudIds.contains(localId) && !protectedIds.contains(localId)) {
                            db.deleteHistoricalRecord(localId);
                            removed++;
                        }
                    }

                    Log.i(TAG, "Sync done. upserted=" + upserts + " removed=" + removed);
                    if (cb != null) cb.onSuccess(upserts);
                })
                .addOnFailureListener(err -> {
                    Log.e(TAG, "Cloud sync failed", err);
                    if (cb != null) cb.onError(friendlyFirestoreError(err, "Sync failed"));
                });
    }

    // -------- WRITES (admin only — the UI must gate this) --------

    /**
     * Create or update a record. Local-first: SQLite is updated immediately
     * so the admin always sees their change, and we try Firestore on top
     * for shared sync. If the cloud write fails, the local record is kept.
     */
    public static void save(Context context, @NonNull BmsHistoricalRecord record,
                             @Nullable WriteCallback cb) {
        String id = record.getRecordId();
        if (id == null || id.trim().isEmpty()) {
            id = "rec-" + UUID.randomUUID().toString();
            record = copyWithId(record, id);
        }
        final BmsHistoricalRecord finalRecord = record;

        // 1) Always persist locally FIRST — guarantees the admin UI updates
        //    and the app keeps working offline or when Firestore is blocked.
        new DatabaseHelper(context).upsertHistoricalRecord(finalRecord);

        // 2) Best-effort cloud sync so other users can receive it.
        if (!FirebaseAvailability.isConfigured(context)) {
            if (cb != null) cb.onError("Saved on this device. Firebase not configured, so other users won't see it yet.");
            return;
        }
        if (!NetworkAvailability.isOnline(context)) {
            if (cb != null) cb.onError("Saved on this device. No internet, so it will not sync to other users until you reconnect.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(FIRESTORE_COLLECTION)
                .document(finalRecord.getRecordId())
                .set(toDocument(finalRecord))
                .addOnSuccessListener(v -> {
                    if (cb != null) cb.onSuccess();
                })
                .addOnFailureListener(err -> {
                    if (cb != null) cb.onError(
                            "Saved on this device, but cloud sync failed: "
                                    + friendlyFirestoreError(err, "Cloud sync error"));
                });
    }

    /**
     * Delete a record. Local-first: the admin's screen updates immediately.
     * Firestore delete is attempted afterwards so the change propagates to
     * other users.
     */
    public static void delete(Context context, @NonNull String recordId,
                               @Nullable WriteCallback cb) {
        // 1) Delete locally FIRST so the admin UI removes the record now.
        new DatabaseHelper(context).deleteHistoricalRecord(recordId);

        // 2) Best-effort cloud delete.
        if (!FirebaseAvailability.isConfigured(context)) {
            if (cb != null) cb.onError("Removed on this device. Firebase not configured, so other users still have it.");
            return;
        }
        if (!NetworkAvailability.isOnline(context)) {
            if (cb != null) cb.onError("Removed on this device. No internet, so other users will keep it until you reconnect.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(FIRESTORE_COLLECTION)
                .document(recordId)
                .delete()
                .addOnSuccessListener(v -> {
                    if (cb != null) cb.onSuccess();
                })
                .addOnFailureListener(err -> {
                    if (cb != null) cb.onError(
                            "Removed on this device, but cloud delete failed: "
                                    + friendlyFirestoreError(err, "Cloud sync error"));
                });
    }

    /** Turn opaque Firestore errors into something the admin can actually act on. */
    private static String friendlyFirestoreError(Exception err, String fallback) {
        String msg = err != null && err.getMessage() != null ? err.getMessage() : "";
        if (msg.contains("PERMISSION_DENIED")) {
            return "Firestore blocked this write. Update your Firebase Console "
                    + "security rules to allow admin writes on the "
                    + "'historical_records' collection, then try again.";
        }
        if (msg.contains("UNAUTHENTICATED")) {
            return "You must sign in with a Firebase admin account to save records.";
        }
        if (msg.contains("UNAVAILABLE") || msg.contains("network")) {
            return "Network issue while reaching Firestore. Check your connection.";
        }
        return msg.isEmpty() ? fallback : msg;
    }

    // -------- Firestore <-> model mapping --------

    private static Map<String, Object> toDocument(BmsHistoricalRecord r) {
        Map<String, Object> m = new HashMap<>();
        m.put("recordId", r.getRecordId());
        m.put("speciesKey", r.getSpeciesKey());
        m.put("latitude", r.getLatitude());
        m.put("longitude", r.getLongitude());
        m.put("year", r.getYear());
        m.put("semester", r.getSemester());
        m.put("station", r.getStation());
        m.put("timeOfArrival", r.getTimeOfArrival());
        m.put("modeOfObservation", r.getModeOfObservation());
        m.put("count", r.getCount());
        m.put("site", r.getSite());
        m.put("barangay", r.getBarangay());
        m.put("elevationMasl", r.getElevationMasl());
        m.put("notes", r.getNotes());
        m.put("sourceLabel", r.getSourceLabel());
        m.put("updatedAt", System.currentTimeMillis());
        return m;
    }

    @Nullable
    private static BmsHistoricalRecord fromDocument(DocumentSnapshot doc) {
        try {
            Double lat = doc.getDouble("latitude");
            Double lng = doc.getDouble("longitude");
            String speciesKey = doc.getString("speciesKey");
            if (lat == null || lng == null || speciesKey == null) return null;

            Long countL = doc.getLong("count");
            Integer count = countL != null ? countL.intValue() : null;
            String source = doc.getString("sourceLabel");

            return new BmsHistoricalRecord(
                    doc.getId(),
                    speciesKey,
                    lat,
                    lng,
                    doc.getString("year"),
                    doc.getString("semester"),
                    doc.getString("station"),
                    doc.getString("timeOfArrival"),
                    doc.getString("modeOfObservation"),
                    count,
                    doc.getString("site"),
                    doc.getString("barangay"),
                    doc.getString("elevationMasl"),
                    doc.getString("notes"),
                    source != null ? source : "PAMB / BMS"
            );
        } catch (Exception e) {
            Log.w(TAG, "Skipping malformed doc " + doc.getId(), e);
            return null;
        }
    }

    private static BmsHistoricalRecord copyWithId(BmsHistoricalRecord r, String newId) {
        return new BmsHistoricalRecord(
                newId,
                r.getSpeciesKey(),
                r.getLatitude(),
                r.getLongitude(),
                r.getYear(),
                r.getSemester(),
                r.getStation(),
                r.getTimeOfArrival(),
                r.getModeOfObservation(),
                r.getCount(),
                r.getSite(),
                r.getBarangay(),
                r.getElevationMasl(),
                r.getNotes(),
                r.getSourceLabel()
        );
    }
}
