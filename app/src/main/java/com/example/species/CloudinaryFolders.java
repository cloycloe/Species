package com.example.species;

/**
 * Logical folders under your Cloudinary Media Library so captures vs scans stay grouped.
 * <p>
 * Resulting paths look like: {@code hamitrekscan/captures/...} and {@code hamitrekscan/scans/...}.
 * Change {@link #ROOT} if you want a different top-level name.
 */
public final class CloudinaryFolders {
    /** Top-level folder — match your upload preset “Asset folder” in Cloudinary (e.g. {@code hamitrekscan_uploads}). */
    public static final String ROOT = "hamitrekscan_uploads";
    /** User-documented species (Document Species / captures). */
    public static final String CAPTURES = ROOT + "/captures";
    /** ML scan photos synced from the app for backup/admin. */
    public static final String SCANS = ROOT + "/scans";

    private CloudinaryFolders() {}
}
