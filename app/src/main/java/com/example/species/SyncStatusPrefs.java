package com.example.species;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

/** Simple shared prefs for user-visible sync timestamps. */
public final class SyncStatusPrefs {
    private static final String PREF = "sync_status_prefs";
    private static final String KEY_LAST_SYNC_ATTEMPT_AT = "last_sync_attempt_at";
    private static final String KEY_LAST_CAPTURE_SYNC_AT = "last_capture_sync_at";
    private static final String KEY_LAST_SCAN_SYNC_AT = "last_scan_sync_at";

    private SyncStatusPrefs() {}

    private static SharedPreferences sp(@NonNull Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void setLastSyncAttemptNow(@NonNull Context ctx) {
        sp(ctx).edit().putLong(KEY_LAST_SYNC_ATTEMPT_AT, System.currentTimeMillis()).apply();
    }

    public static long getLastSyncAttemptAt(@NonNull Context ctx) {
        return sp(ctx).getLong(KEY_LAST_SYNC_ATTEMPT_AT, 0L);
    }

    public static void setLastCaptureSyncNow(@NonNull Context ctx) {
        sp(ctx).edit().putLong(KEY_LAST_CAPTURE_SYNC_AT, System.currentTimeMillis()).apply();
    }

    public static long getLastCaptureSyncAt(@NonNull Context ctx) {
        return sp(ctx).getLong(KEY_LAST_CAPTURE_SYNC_AT, 0L);
    }

    public static void setLastScanSyncNow(@NonNull Context ctx) {
        sp(ctx).edit().putLong(KEY_LAST_SCAN_SYNC_AT, System.currentTimeMillis()).apply();
    }

    public static long getLastScanSyncAt(@NonNull Context ctx) {
        return sp(ctx).getLong(KEY_LAST_SCAN_SYNC_AT, 0L);
    }
}

