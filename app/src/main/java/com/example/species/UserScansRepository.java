package com.example.species;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.io.File;

/**
 * Cloud backup for local SQLite scans so uninstall/reinstall can restore the list and map pins.
 *
 * Notes:
 * - Pushes metadata to Firestore; best-effort photo upload writes {@code photoUrl} when configured.
 * - {@link #pullLatest} merges cloud rows into SQLite and preserves local thumbnails unless the cloud has {@code photoUrl}.
 */
public final class UserScansRepository {
    private static final String PREF_SYNC = "user_scans_sync";
    private static final String KEY_PENDING_REMOTE_DELETES = "pending_remote_scan_deletes";

    private UserScansRepository() {}

    /**
     * After removing a scan locally, removes the matching Firestore docs so {@link #pullLatest}
     * does not bring it back. Safe to call when cloud id / uid are missing (no-op).
     * <p>
     * Queues a pending delete before touching the network so a concurrent {@link #pullLatest}
     * cannot re-import the document while delete is in flight. Callers should pass the same
     * doc id {@link #pushPending} uses — if SQLite has no {@code cloud_id} yet, use {@code scan_} + local id.
     */
    public static void notifyScanDeleted(@NonNull Context context, @Nullable String ownerUid, @Nullable String cloudId) {
        if (ownerUid == null || ownerUid.trim().isEmpty()) return;
        if (cloudId == null || cloudId.trim().isEmpty()) return;
        Context app = context.getApplicationContext();
        String uid = ownerUid.trim();
        String cid = cloudId.trim();

        // Must run before any async Firestore work so sync/pull cannot resurrect the row first.
        enqueuePendingRemoteDelete(app, uid, cid);

        if (!FirebaseAvailability.isConfigured(context)) return;

        if (!NetworkAvailability.isOnline(app)) return;

        FirebaseFirestore fs = FirebaseFirestore.getInstance();
        String adminDocId = uid + "_" + cid;
        fs.collection("users")
                .document(uid)
                .collection("scans")
                .document(cid)
                .delete()
                .addOnSuccessListener(unused -> fs.collection("all_scans")
                        .document(adminDocId)
                        .delete()
                        .addOnCompleteListener(t -> removePendingRemoteDelete(app, uid, cid)))
                .addOnFailureListener(e -> { /* pending queue already has entry; flushPending will retry */ });
    }

    private static SharedPreferences syncPrefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_SYNC, Context.MODE_PRIVATE);
    }

    private static void enqueuePendingRemoteDelete(Context context, String uid, String cloudId) {
        SharedPreferences sp = syncPrefs(context);
        Set<String> prev = sp.getStringSet(KEY_PENDING_REMOTE_DELETES, null);
        Set<String> next = new HashSet<>();
        if (prev != null) next.addAll(prev);
        next.add(uid + "|" + cloudId);
        sp.edit().putStringSet(KEY_PENDING_REMOTE_DELETES, next).apply();
    }

    private static void removePendingRemoteDelete(Context context, String uid, String cloudId) {
        SharedPreferences sp = syncPrefs(context);
        Set<String> prev = sp.getStringSet(KEY_PENDING_REMOTE_DELETES, null);
        if (prev == null) return;
        Set<String> next = new HashSet<>(prev);
        next.remove(uid + "|" + cloudId);
        sp.edit().putStringSet(KEY_PENDING_REMOTE_DELETES, next).apply();
    }

    private static Set<String> getPendingRemoteDeletes(Context context) {
        Set<String> prev = syncPrefs(context).getStringSet(KEY_PENDING_REMOTE_DELETES, null);
        return prev != null ? new HashSet<>(prev) : new HashSet<>();
    }

    private static boolean isPendingRemoteDelete(@NonNull Context appContext, String uid, String cloudId) {
        return getPendingRemoteDeletes(appContext).contains(uid + "|" + cloudId);
    }

    /** Retries Firestore deletes that were queued while offline. */
    private static void flushPendingRemoteDeletes(@NonNull Context context) {
        if (!NetworkAvailability.isOnline(context)) return;
        if (!FirebaseAvailability.isConfigured(context)) return;
        Set<String> pending = getPendingRemoteDeletes(context);
        if (pending.isEmpty()) return;

        FirebaseFirestore fs = FirebaseFirestore.getInstance();
        Context app = context.getApplicationContext();
        for (String key : pending) {
            String[] parts = key.split("\\|", 2);
            if (parts.length != 2) continue;
            String uid = parts[0];
            String cid = parts[1];
            String adminDocId = uid + "_" + cid;
            fs.collection("users").document(uid).collection("scans").document(cid).delete()
                    .addOnSuccessListener(unused -> fs.collection("all_scans").document(adminDocId).delete()
                            .addOnCompleteListener(t -> removePendingRemoteDelete(app, uid, cid)))
                    .addOnFailureListener(e -> { /* keep queued */ });
        }
    }

    public static void onLocalScanSaved(@NonNull Context context, int localScanId) {
        String uid = getUidIfAvailable();
        if (uid == null) return;
        new DatabaseHelper(context).setScanOwnerAndNeedsSync(localScanId, uid);
        syncBestEffort(context);
    }

    public static void syncBestEffort(@NonNull Context context) {
        if (!NetworkAvailability.isOnline(context)) return;
        if (!FirebaseAvailability.isConfigured(context)) return;
        String uid = getUidIfAvailable();
        if (uid == null) return;

        flushPendingRemoteDeletes(context);

        // 1) Push local pending scans.
        pushPending(context, uid, new Runnable() {
            @Override
            public void run() {
                // 2) Pull cloud scans to restore on reinstall.
                pullLatest(context, uid, null);
            }
        });
    }

    private static void pushPending(@NonNull Context context, @NonNull String uid, @Nullable Runnable done) {
        DatabaseHelper db = new DatabaseHelper(context);
        List<ScanItem> pending = db.getPendingScansForUser(uid);
        if (pending.isEmpty()) {
            if (done != null) done.run();
            return;
        }

        FirebaseFirestore fs = FirebaseFirestore.getInstance();
        Context appCtx = context.getApplicationContext();
        for (ScanItem s : pending) {
            String cloudId = "scan_" + s.getId(); // stable enough per-device; doc id stored after first upload
            if (isPendingRemoteDelete(appCtx, uid, cloudId)) continue;
            try { db.setScanSyncState(s.getId(), DatabaseHelper.SCAN_SYNC_UPLOADING); } catch (Exception ignored) {}

            Map<String, Object> data = new HashMap<>();
            data.put("ownerUid", uid);
            data.put("speciesName", s.getSpeciesName());
            data.put("scanDate", s.getScanDate());
            data.put("notes", s.getNotes());
            data.put("latitude", s.getLatitude());
            data.put("longitude", s.getLongitude());
            data.put("updatedAt", System.currentTimeMillis());
            // Include owner name for admin lists.
            try {
                String displayName = new SessionManager(context).getDisplayName();
                data.put("ownerName", displayName != null ? displayName : "");
            } catch (Exception ignored) {
                data.put("ownerName", "");
            }
            FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
            data.put("ownerEmail", u != null ? u.getEmail() : "");
            // Also write to a top-level collection so admins can query without collectionGroup rules.
            String adminDocId = uid + "_" + cloudId;

            // Best-effort upload of the scan photo so admins can view it.
            // If upload fails, we still sync metadata.
            String localPath = s.getImagePath();
            if (localPath != null && !localPath.trim().isEmpty()) {
                uploadScanPhotoBestEffort(context, uid, cloudId, localPath.trim(), url -> {
                    if (isPendingRemoteDelete(appCtx, uid, cloudId)) return;
                    Map<String, Object> dataWithPhoto = new HashMap<>(data);
                    if (url != null && !url.trim().isEmpty()) dataWithPhoto.put("photoUrl", url.trim());
                    fs.collection("users")
                            .document(uid)
                            .collection("scans")
                            .document(cloudId)
                            .set(dataWithPhoto, SetOptions.merge())
                            .addOnSuccessListener(unused -> {
                                try { db.setScanCloudId(s.getId(), cloudId); } catch (Exception ignored) {}
                            })
                            .addOnFailureListener(unused -> {
                                try { db.setScanSyncState(s.getId(), DatabaseHelper.SCAN_SYNC_FAILED); } catch (Exception ignored) {}
                            });
                    fs.collection("all_scans")
                            .document(adminDocId)
                            .set(dataWithPhoto, SetOptions.merge());
                });
                continue;
            }

            fs.collection("users")
                    .document(uid)
                    .collection("scans")
                    .document(cloudId)
                    .set(data, SetOptions.merge())
                    .addOnSuccessListener(unused -> {
                        try { db.setScanCloudId(s.getId(), cloudId); } catch (Exception ignored) {}
                    })
                    .addOnFailureListener(unused -> {
                        try { db.setScanSyncState(s.getId(), DatabaseHelper.SCAN_SYNC_FAILED); } catch (Exception ignored) {}
                    });
            fs.collection("all_scans")
                    .document(adminDocId)
                    .set(data, SetOptions.merge());
        }

        if (done != null) done.run();
    }

    private interface PhotoUrlCallback { void onDone(@Nullable String url); }

    private static void uploadScanPhotoBestEffort(@NonNull Context context,
                                                  @NonNull String uid,
                                                  @NonNull String cloudId,
                                                  @NonNull String imagePath,
                                                  @NonNull PhotoUrlCallback cb) {
        try {
            // If this is already a remote URL, just reuse it.
            if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
                cb.onDone(imagePath);
                return;
            }
        } catch (Exception ignored) {
        }

        try {
            // Prefer Cloudinary if configured (same strategy as captures).
            if (CloudinaryConfig.isConfigured()) {
                android.net.Uri uri = imagePath.startsWith("content://") || imagePath.startsWith("file://")
                        ? android.net.Uri.parse(imagePath)
                        : android.net.Uri.fromFile(new File(imagePath));
                CloudinaryUploader.uploadImage(context.getApplicationContext(), uri,
                        CloudinaryFolders.SCANS,
                        new CapturesRepository.UploadCallback() {
                    @Override public void onSuccess(String downloadUrl) { cb.onDone(downloadUrl); }
                    @Override public void onError(String message) { cb.onDone(null); }
                });
                return;
            }

            StorageReference ref = FirebaseStorage.getInstance()
                    .getReference()
                    .child("scans")
                    .child(uid)
                    .child(cloudId + ".jpg");

            android.net.Uri uri = imagePath.startsWith("content://") || imagePath.startsWith("file://")
                    ? android.net.Uri.parse(imagePath)
                    : android.net.Uri.fromFile(new File(imagePath));

            ref.putFile(uri)
                    .continueWithTask(task -> ref.getDownloadUrl())
                    .addOnSuccessListener(u -> cb.onDone(u != null ? u.toString() : null))
                    .addOnFailureListener(e -> cb.onDone(null));
        } catch (Exception ignored) {
            cb.onDone(null);
        }
    }

    private static void pullLatest(@NonNull Context context, @NonNull String uid, @Nullable Runnable done) {
        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("scans")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(500)
                .get()
                .addOnSuccessListener(snapshot -> {
                    DatabaseHelper db = new DatabaseHelper(context);
                    Set<String> pendingDelete = getPendingRemoteDeletes(context);
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String cloudId = doc.getId();
                        if (pendingDelete.contains(uid + "|" + cloudId)) {
                            continue;
                        }
                        if (Boolean.TRUE.equals(doc.getBoolean("deleted"))) {
                            continue;
                        }
                        String speciesName = doc.getString("speciesName");
                        String scanDate = doc.getString("scanDate");
                        String notes = doc.getString("notes");
                        Double lat = doc.getDouble("latitude");
                        Double lng = doc.getDouble("longitude");
                        Long updatedAt = doc.getLong("updatedAt");
                        String photoUrl = doc.getString("photoUrl");
                        db.upsertScanFromCloud(
                                uid,
                                cloudId,
                                speciesName,
                                scanDate,
                                notes,
                                lat,
                                lng,
                                updatedAt != null ? updatedAt : 0L,
                                photoUrl
                        );
                    }
                    if (done != null) done.run();
                })
                .addOnFailureListener(unused -> {
                    if (done != null) done.run();
                });
    }

    @Nullable
    private static String getUidIfAvailable() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }
}

