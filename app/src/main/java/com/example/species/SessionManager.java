package com.example.species;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatActivity;

public class SessionManager {
    public static final String PREFS_NAME = "species_prefs";
    public static final String PROVIDER_LOCAL = "local";
    public static final String PROVIDER_FIREBASE = "firebase";

    private static final String KEY_USER_FULL_NAME = "user_full_name";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_USER_ROLE = "user_role";
    private static final String KEY_AUTH_PROVIDER = "auth_provider";
    private static final String KEY_LOGGED_IN = "is_logged_in";
    private static final String KEY_LAST_PROFILE_SYNC_AT = "last_profile_sync_at";

    private final SharedPreferences sharedPreferences;

    public SessionManager(Context context) {
        sharedPreferences = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String fullName, String email, String role, String provider) {
        sharedPreferences.edit()
                .putString(KEY_USER_FULL_NAME, fullName)
                .putString(KEY_USER_EMAIL, email)
                .putString(KEY_USER_ROLE, UserRoles.normalize(role))
                .putString(KEY_AUTH_PROVIDER, provider)
                .putBoolean(KEY_LOGGED_IN, true)
                .apply();
    }

    public void clearSession() {
        sharedPreferences.edit()
                .remove(KEY_USER_FULL_NAME)
                .remove(KEY_USER_EMAIL)
                .remove(KEY_USER_ROLE)
                .remove(KEY_AUTH_PROVIDER)
                .remove(KEY_LAST_PROFILE_SYNC_AT)
                .putBoolean(KEY_LOGGED_IN, false)
                .apply();
    }

    public boolean hasActiveSession() {
        return sharedPreferences.getBoolean(KEY_LOGGED_IN, false);
    }

    public String getFullName() {
        return sharedPreferences.getString(KEY_USER_FULL_NAME, null);
    }

    /**
     * Returns a human-friendly name suitable for headers / greetings.
     * Falls back to a prettified local-part of the email when the stored
     * fullName is missing or is the email itself (which happens when Firebase
     * users signed up without setting a display name).
     *
     * Example: "richard.fuertes@dorsu.edu.ph" -> "Richard Fuertes"
     */
    public String getDisplayName() {
        String fullName = getFullName();
        String email = getEmail();

        boolean nameLooksLikeEmail = fullName != null
                && (fullName.equalsIgnoreCase(email) || fullName.contains("@"));

        if (fullName != null && !fullName.trim().isEmpty() && !nameLooksLikeEmail) {
            return fullName.trim();
        }

        if (email != null && !email.trim().isEmpty()) {
            return prettifyEmailLocalPart(email);
        }

        return "there";
    }

    private String prettifyEmailLocalPart(String email) {
        String local = email;
        int at = email.indexOf('@');
        if (at > 0) local = email.substring(0, at);
        // Split on common separators, capitalize each token.
        String[] parts = local.split("[._\\-]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase());
        }
        return sb.length() == 0 ? local : sb.toString();
    }

    public String getEmail() {
        return sharedPreferences.getString(KEY_USER_EMAIL, null);
    }

    public String getRole() {
        return UserRoles.normalize(sharedPreferences.getString(KEY_USER_ROLE, UserRoles.USER));
    }

    public String getProvider() {
        return sharedPreferences.getString(KEY_AUTH_PROVIDER, PROVIDER_LOCAL);
    }

    public void setLastProfileSyncAt(long timestampMillis) {
        sharedPreferences.edit()
                .putLong(KEY_LAST_PROFILE_SYNC_AT, timestampMillis)
                .apply();
    }

    public long getLastProfileSyncAt() {
        return sharedPreferences.getLong(KEY_LAST_PROFILE_SYNC_AT, 0L);
    }

    public boolean isSpeciesManager() {
        return UserRoles.canManageSpecies(getRole());
    }

    /**
     * Species managers should not use researcher-only screens (scan/history/etc.).
     * Call early in {@link AppCompatActivity#onCreate}; finishes the activity when redirecting.
     *
     * @return true if this user was redirected and the caller should stop initializing the activity
     */
    public static boolean redirectSpeciesManagerToAdmin(AppCompatActivity activity) {
        SessionManager sm = new SessionManager(activity);
        if (!sm.isSpeciesManager()) {
            return false;
        }
        Intent intent = new Intent(activity, AdminPanel.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
        activity.finish();
        return true;
    }
}
