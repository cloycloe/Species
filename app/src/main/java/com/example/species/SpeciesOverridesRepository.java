package com.example.species;

import android.content.Context;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import org.json.JSONObject;

import java.util.Iterator;

public final class SpeciesOverridesRepository {
    private static final String COLLECTION = "species_overrides";

    private SpeciesOverridesRepository() {}

    public interface Callback {
        void onSuccess();
        void onError(String message);
    }

    /** Best-effort pull of all overrides into local cache. */
    public static void syncToCache(Context context, Callback cb) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .get()
                .addOnSuccessListener(snap -> {
                    try {
                        JSONObject root = new JSONObject();
                        for (com.google.firebase.firestore.DocumentSnapshot d : snap.getDocuments()) {
                            JSONObject obj = new JSONObject();
                            for (String k : d.getData() != null ? d.getData().keySet() : java.util.Collections.<String>emptySet()) {
                                Object v = d.get(k);
                                obj.put(k, v);
                            }
                            root.put(d.getId(), obj);
                        }
                        SpeciesOverridesCache.setRawJson(context, root.toString());
                    } catch (Exception ignored) {
                    }
                    if (cb != null) cb.onSuccess();
                })
                .addOnFailureListener(e -> {
                    if (cb != null) cb.onError(e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Unable to sync overrides.");
                });
    }

    /** Save one override doc and update local cache. */
    public static void upsert(Context context, String speciesKey, JSONObject override, Callback cb) {
        if (speciesKey == null || speciesKey.trim().isEmpty()) {
            if (cb != null) cb.onError("Invalid species key.");
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(speciesKey)
                .set(jsonToMap(override))
                .addOnSuccessListener(unused -> syncToCache(context, cb))
                .addOnFailureListener(e -> {
                    if (cb != null) cb.onError(e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Unable to save override.");
                });
    }

    private static java.util.Map<String, Object> jsonToMap(JSONObject json) {
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        if (json == null) return map;
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            Object v = json.opt(k);
            map.put(k, v);
        }
        return map;
    }
}

