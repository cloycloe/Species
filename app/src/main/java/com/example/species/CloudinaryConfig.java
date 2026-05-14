package com.example.species;

/**
 * Optional Cloudinary setup for capture photos (unsigned upload preset — no API secret in the app).
 * <p>
 * In {@code local.properties} (project root, not committed), add:
 * <pre>
 * cloudinary.cloud_name=YOUR_CLOUD_NAME
 * cloudinary.upload_preset=YOUR_UNSIGNED_PRESET
 * </pre>
 * In the Cloudinary dashboard: Settings → Upload → Upload presets → Add unsigned preset;
 * enable “Unsigned” signing mode and allow image uploads.
 * <p>
 * <b>Folders from the app:</b> uploads go under {@code hamitrekscan_uploads/captures} and {@code hamitrekscan_uploads/scans}
 * (see {@link CloudinaryFolders}). Your preset must allow the {@code folder} parameter for unsigned uploads:
 * open the preset → enable permissions so clients can pass {@code folder} (wording varies; if uploads fail with
 * an error about folder, either adjust the preset or set a single default folder only in the preset).
 * Rebuild the app after editing {@code local.properties}.
 */
public final class CloudinaryConfig {
    private CloudinaryConfig() {}

    public static boolean isConfigured() {
        // Demo + thesis build: Cloudinary is disabled. Use Firebase Storage instead.
        return false;
    }

    public static String cloudName() {
        return BuildConfig.CLOUDINARY_CLOUD_NAME != null ? BuildConfig.CLOUDINARY_CLOUD_NAME.trim() : "";
    }

    public static String uploadPreset() {
        return BuildConfig.CLOUDINARY_UPLOAD_PRESET != null ? BuildConfig.CLOUDINARY_UPLOAD_PRESET.trim() : "";
    }
}
