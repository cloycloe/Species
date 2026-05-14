package com.example.species;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.Locale;

/**
 * Cached species text overrides (display name, description, scientific name, etc.)
 * stored in SharedPreferences so scan classification can read them synchronously
 * without hitting the network.
 *
 * These overrides never affect the ML model outputs (labels / probabilities) —
 * they only change what the UI displays for a given label key.
 */
public final class SpeciesOverridesCache {
    private static final String PREFS = SessionManager.PREFS_NAME; // "species_prefs"
    private static final String KEY_JSON = "species_overrides_json";

    private SpeciesOverridesCache() {}

    public static void setRawJson(Context context, String json) {
        SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_JSON, json != null ? json : "{}").apply();
    }

    public static String getRawJson(Context context) {
        SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_JSON, "{}");
        return raw == null ? "{}" : raw;
    }

    /** Returns the override object for a species key, or null if none. */
    @Nullable
    public static JSONObject getOverride(Context context, String speciesKey) {
        if (speciesKey == null || speciesKey.trim().isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(getRawJson(context));
            String k = normalizeKey(speciesKey);
            if (root.has(k)) {
                return root.optJSONObject(k);
            }
            // Backward compatibility if keys were stored un-normalized
            if (root.has(speciesKey.trim())) {
                return root.optJSONObject(speciesKey.trim());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Merge base details with override values (override wins). */
    public static JSONObject mergedDetails(Context context, String speciesKey, @Nullable JSONObject base) {
        try {
            JSONObject out = base != null ? new JSONObject(base.toString()) : new JSONObject();
            JSONObject o = getOverride(context, speciesKey);
            if (o == null) return out;
            Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                out.put(key, o.opt(key));
            }
            return out;
        } catch (Exception ignored) {
            return base;
        }
    }

    private static String normalizeKey(String s) {
        return s.trim().toLowerCase(Locale.US).replace('_', ' ');
    }
}

