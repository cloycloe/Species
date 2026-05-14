package com.example.species;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lightweight local status cache for capture uploads.
 * Captures are primarily stored in Firestore, but we keep a local status so the UI can show
 * "Uploading…" / "Failed" immediately after user actions.
 */
public final class CaptureSyncStatusStore {
    private static final String PREF = "capture_sync_status";
    private static final String KEY_PREFIX = "cap_";

    public static final int STATE_UNKNOWN = 0;
    public static final int STATE_UPLOADING = 1;
    public static final int STATE_SYNCED = 2;
    public static final int STATE_FAILED = 3;

    private CaptureSyncStatusStore() {}

    private static SharedPreferences sp(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static String key(@NonNull String captureId) {
        return KEY_PREFIX + captureId;
    }

    public static void setState(@NonNull Context ctx, @NonNull String captureId, int state) {
        sp(ctx).edit().putInt(key(captureId), state).apply();
    }

    public static int getState(@NonNull Context ctx, @Nullable String captureId) {
        if (captureId == null || captureId.trim().isEmpty()) return STATE_UNKNOWN;
        return sp(ctx).getInt(key(captureId.trim()), STATE_UNKNOWN);
    }

    public static void clear(@NonNull Context ctx, @Nullable String captureId) {
        if (captureId == null || captureId.trim().isEmpty()) return;
        sp(ctx).edit().remove(key(captureId.trim())).apply();
    }
}

