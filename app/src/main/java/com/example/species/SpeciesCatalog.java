package com.example.species;

import androidx.annotation.Nullable;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads species keys and display names from {@code res/raw/class_descriptions.json}
 * so map filters and BMS validation stay aligned with the trained model labels.
 */
public final class SpeciesCatalog {

    private static final String TAG = "SpeciesCatalog";

    private final Context context;
    private final Map<String, String> keyToDisplayName;

    public SpeciesCatalog(Context context) {
        this.context = context.getApplicationContext();
        keyToDisplayName = new HashMap<>();
        load(context);
    }

    private void load(Context context) {
        try {
            int resId = context.getResources().getIdentifier("class_descriptions", "raw", context.getPackageName());
            if (resId == 0) {
                return;
            }
            InputStream inputStream = context.getResources().openRawResource(resId);
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
            reader.close();
            JSONObject root = new JSONObject(json.toString());
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject obj = root.optJSONObject(key);
                String display = obj != null && obj.has("name") ? obj.optString("name", key) : key;
                keyToDisplayName.put(key, display);
            }
            Log.d(TAG, "Loaded " + keyToDisplayName.size() + " species entries");
        } catch (Exception e) {
            Log.e(TAG, "Failed to load class_descriptions", e);
        }
    }

    public boolean isValidSpeciesKey(String speciesKey) {
        if (speciesKey == null) {
            return false;
        }
        String trimmed = speciesKey.trim();
        return keyToDisplayName.containsKey(trimmed)
                || keyToDisplayName.containsKey(normalizeKey(trimmed));
    }

    /** Resolve label from scan result / UI to a catalog key if possible. */
    public String resolveKeyFromScanLabel(@Nullable String scanSpeciesName) {
        if (scanSpeciesName == null || scanSpeciesName.trim().isEmpty()) {
            return "";
        }
        String raw = scanSpeciesName.trim();
        if (keyToDisplayName.containsKey(raw)) {
            return raw;
        }
        String normalized = normalizeKey(raw);
        if (keyToDisplayName.containsKey(normalized)) {
            return normalized;
        }
        for (Map.Entry<String, String> e : keyToDisplayName.entrySet()) {
            if (raw.equalsIgnoreCase(e.getValue())) {
                return e.getKey();
            }
            if (normalized.equals(normalizeKey(e.getValue()))) {
                return e.getKey();
            }
        }
        return normalized;
    }

    public String getDisplayName(String speciesKey) {
        if (speciesKey == null) {
            return "";
        }
        // Apply cached admin override name if present (display-only).
        try {
            JSONObject o = SpeciesOverridesCache.getOverride(context, speciesKey);
            if (o != null && o.has("name")) {
                String n = o.optString("name", "");
                if (n != null && !n.trim().isEmpty()) {
                    return n.trim();
                }
            }
        } catch (Exception ignored) {
        }
        String k = speciesKey.trim();
        if (keyToDisplayName.containsKey(k)) {
            return keyToDisplayName.get(k);
        }
        String norm = normalizeKey(k);
        if (keyToDisplayName.containsKey(norm)) {
            return keyToDisplayName.get(norm);
        }
        return speciesKey;
    }

    public List<String> sortedSpeciesKeys() {
        List<String> keys = new ArrayList<>(keyToDisplayName.keySet());
        Collections.sort(keys);
        return keys;
    }

    private static String normalizeKey(String s) {
        return s.trim().toLowerCase(Locale.US).replace('_', ' ');
    }
}
