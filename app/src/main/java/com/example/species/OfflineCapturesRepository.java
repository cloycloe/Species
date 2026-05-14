package com.example.species;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;

/**
 * Offline-first queue for captures.
 *
 * Strategy:
 * - Always save a local "pending capture" row first ({@link DocumentSpeciesActivity}).
 * - Prefer durable photo paths ({@link CapturePhotoStorage}) so gallery URIs do not expire before sync.
 * - When online, push pending rows to Firestore and upload photo (if present).
 * - On success, remove from the pending table (cloud list becomes the source of truth).
 * <p>
 * Sync triggers: {@link SpeciesApplication} / {@link CaptureSyncNetworkObserver}, {@link MyCapturesActivity},
 * and the user "Retry sync" control on pending cards.
 */
public final class OfflineCapturesRepository {
    private OfflineCapturesRepository() {}

    /** Broadcast action fired when a pending capture finishes a sync attempt (success/fail). */
    public static final String ACTION_PENDING_CAPTURE_SYNC_CHANGED =
            "com.example.species.ACTION_PENDING_CAPTURE_SYNC_CHANGED";
    public static final String EXTRA_DOC_ID = "docId";

    public static void syncBestEffort(@NonNull Context context) {
        Context app = context.getApplicationContext();
        if (!NetworkAvailability.isOnline(app)) return;
        if (!FirebaseAvailability.isConfigured(app)) return;

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;

        DatabaseHelper db = new DatabaseHelper(app);
        List<DatabaseHelper.PendingCaptureRow> pending = db.listPendingCapturesForUser(u.getUid());
        if (pending.isEmpty()) return;

        for (DatabaseHelper.PendingCaptureRow row : pending) {
            if (row == null) continue;
            if (row.syncState == DatabaseHelper.CAPTURE_SYNC_UPLOADING) continue;

            try { db.setPendingCaptureSyncState(row.localId, DatabaseHelper.CAPTURE_SYNC_UPLOADING, ""); }
            catch (Exception ignored) {}

            // 1) Ensure Firestore document exists (without photo first).
            CapturesRepository.upsertNew(app,
                    row.docId,
                    null,
                    safe(row.commonName),
                    safe(row.scientificName),
                    safe(row.description),
                    row.latitude,
                    row.longitude,
                    safe(row.notes),
                    row.observedAt > 0 ? row.observedAt : row.createdAt,
                    null,
                    null,
                    emptyToNull(row.timeOfArrival),
                    null,
                    emptyToNull(row.modeOfObservation),
                    emptyToNull(row.startTime),
                    emptyToNull(row.endTime),
                    null,
                    null,
                    null,
                    null,
                    new CapturesRepository.OpCallback() {
                        @Override public void onSuccess() {
                            // 2) Upload photo if present, then patch URL.
                            if (!TextUtils.isEmpty(row.photoPath)) {
                                Uri localUri = resolveLocalPhotoUri(row.photoPath);
                                CapturesRepository.uploadPhoto(app,
                                        localUri,
                                        u.getUid(),
                                        row.docId,
                                        new CapturesRepository.UploadCallback() {
                                            @Override public void onSuccess(String downloadUrl) {
                                                CapturesRepository.patchPhotoUrl(row.docId, downloadUrl,
                                                        new CapturesRepository.OpCallback() {
                                                            @Override public void onSuccess() {
                                                                finishSuccess(app, db, row.localId, row.docId);
                                                            }

                                                            @Override public void onError(String message) {
                                                                finishSuccess(app, db, row.localId, row.docId);
                                                            }
                                                        });
                                            }

                                            @Override public void onError(String message) {
                                                // Capture is already saved in Firestore; keep pending so user can retry photo later.
                                                try {
                                                    db.setPendingCaptureSyncState(row.localId, DatabaseHelper.CAPTURE_SYNC_FAILED,
                                                            "Saved, but photo upload failed");
                                                } catch (Exception ignored) {}
                                            notifySyncChanged(app, row.docId);
                                            }
                                        });
                            } else {
                                finishSuccess(app, db, row.localId, row.docId);
                            }
                        }

                        @Override public void onError(String message) {
                            try {
                                db.setPendingCaptureSyncState(row.localId, DatabaseHelper.CAPTURE_SYNC_FAILED,
                                        TextUtils.isEmpty(message) ? "Save failed" : message);
                            } catch (Exception ignored) {}
                        notifySyncChanged(app, row.docId);
                        }
                    });
        }
    }

    private static void finishSuccess(Context app, DatabaseHelper db, int localId, String docId) {
        try { db.setPendingCaptureSyncState(localId, DatabaseHelper.CAPTURE_SYNC_SYNCED, ""); } catch (Exception ignored) {}
        try { db.deletePendingCapture(localId); } catch (Exception ignored) {}
        try { SyncStatusPrefs.setLastCaptureSyncNow(app); } catch (Exception ignored) {}
        notifySyncChanged(app, docId);
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private static String emptyToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static Uri resolveLocalPhotoUri(String photoPath) {
        if (TextUtils.isEmpty(photoPath)) return null;
        String p = photoPath.trim();
        if (p.startsWith("content://") || p.startsWith("file://")) {
            return Uri.parse(p);
        }
        return Uri.fromFile(new java.io.File(p));
    }

    private static void notifySyncChanged(Context app, String docId) {
        try {
            Intent i = new Intent(ACTION_PENDING_CAPTURE_SYNC_CHANGED);
            i.putExtra(EXTRA_DOC_ID, docId != null ? docId : "");
            app.sendBroadcast(i);
        } catch (Exception ignored) {
        }
    }
}

