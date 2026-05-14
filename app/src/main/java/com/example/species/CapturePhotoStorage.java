package com.example.species;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Keeps capture photos in app-controlled storage before enqueueing offline sync.
 * <p>
 * Gallery {@code content://} URIs can expire or be revoked after the picker closes—copying
 * avoids silent sync failures days later. Camera shots via {@code FileProvider} already live on
 * disk; we return that absolute path without copying when reliable.
 */
public final class CapturePhotoStorage {

    private static final String SUBDIR = "pending_captures";

    private CapturePhotoStorage() {}

    /**
     * Returns an absolute filesystem path suitable for {@link OfflineCapturesRepository}, or null
     * if there is no photo or persistence fails.
     */
    @Nullable
    public static String persistForOfflineQueue(@NonNull Context context, @Nullable Uri uri, @NonNull String docId) {
        if (uri == null) return null;

        // Already on disk (common for camera FileProvider output).
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            try {
                String path = uri.getPath();
                if (path != null) {
                    File f = new File(path);
                    if (f.exists() && f.isFile()) return f.getAbsolutePath();
                }
            } catch (Exception ignored) {
            }
        }

        File dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (dir == null) dir = context.getFilesDir();
        File pendingRoot = new File(dir, SUBDIR);
        if (!pendingRoot.exists() && !pendingRoot.mkdirs()) return null;

        String safeId = docId.replaceAll("[^a-zA-Z0-9_-]", "_");
        if (safeId.length() > 48) safeId = safeId.substring(0, 48);
        File out = new File(pendingRoot, "cap_" + System.currentTimeMillis() + "_" + safeId + ".jpg");

        try (InputStream in = context.getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(out)) {
            if (in == null) return null;
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                fos.write(buf, 0, n);
            }
            fos.flush();
            return out.getAbsolutePath();
        } catch (Exception ignored) {
            try {
                if (out.exists()) /*noinspection ResultOfMethodCallIgnored*/ out.delete();
            } catch (Exception ignored2) {
            }
            return null;
        }
    }
}
