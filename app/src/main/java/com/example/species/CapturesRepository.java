package com.example.species;

import androidx.annotation.Nullable;

import android.content.Context;
import android.net.Uri;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.android.gms.tasks.Task;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class CapturesRepository {
    private static final String COLLECTION = "captures";

    private CapturesRepository() {}

    public interface ListCallback {
        void onSuccess(List<CaptureItem> items);
        void onError(String message);
    }

    public interface OpCallback {
        void onSuccess();
        void onError(String message);
    }

    public interface UploadCallback {
        void onSuccess(String downloadUrl);
        void onError(String message);
    }

    public static void listForUser(String uid, ListCallback cb) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .whereEqualTo("ownerUid", uid)
                .get()
                .addOnSuccessListener(snap -> {
                    List<CaptureItem> items = mapList(snap.getDocuments());
                    // Avoid requiring a composite index by sorting client-side.
                    Collections.sort(items, (a, b) -> Long.compare(b.getUpdatedAt(), a.getUpdatedAt()));
                    cb.onSuccess(items);
                })
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    public static void listAll(ListCallback cb) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(snap -> cb.onSuccess(mapList(snap.getDocuments())))
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    public static String newDocId() {
        return FirebaseFirestore.getInstance().collection(COLLECTION).document().getId();
    }

    public static void upsert(
            Context context,
            @Nullable String id,
            @Nullable String photoUrl,
            String commonName,
            String scientificName,
            String description,
            @Nullable Double lat,
            @Nullable Double lng,
            String notes,
            @Nullable Long observedAtMillis,
            @Nullable String locationName,
            @Nullable String station,
            @Nullable String timeOfArrival,
            @Nullable Integer numberOfIndividuals,
            @Nullable String modeOfObservation,
            @Nullable String startTime,
            @Nullable String endTime,
            @Nullable String lengthOfTransect,
            @Nullable String weatherCondition,
            @Nullable String elevationMasl,
            @Nullable String observer,
            OpCallback cb
    ) {
        upsertInternal(context, id, photoUrl, commonName, scientificName, description, lat, lng, notes,
                observedAtMillis,
                locationName,
                station,
                timeOfArrival,
                numberOfIndividuals,
                modeOfObservation,
                startTime,
                endTime,
                lengthOfTransect,
                weatherCondition,
                elevationMasl,
                observer,
                false,
                cb);
    }

    /** Create a new capture with a known document id (used when uploading a photo first). */
    public static void upsertNew(
            Context context,
            String docId,
            @Nullable String photoUrl,
            String commonName,
            String scientificName,
            String description,
            @Nullable Double lat,
            @Nullable Double lng,
            String notes,
            @Nullable Long observedAtMillis,
            @Nullable String locationName,
            @Nullable String station,
            @Nullable String timeOfArrival,
            @Nullable Integer numberOfIndividuals,
            @Nullable String modeOfObservation,
            @Nullable String startTime,
            @Nullable String endTime,
            @Nullable String lengthOfTransect,
            @Nullable String weatherCondition,
            @Nullable String elevationMasl,
            @Nullable String observer,
            OpCallback cb
    ) {
        upsertInternal(context, docId, photoUrl, commonName, scientificName, description, lat, lng, notes,
                observedAtMillis,
                locationName,
                station,
                timeOfArrival,
                numberOfIndividuals,
                modeOfObservation,
                startTime,
                endTime,
                lengthOfTransect,
                weatherCondition,
                elevationMasl,
                observer,
                true,
                cb);
    }

    private static void upsertInternal(
            Context context,
            @Nullable String id,
            @Nullable String photoUrl,
            String commonName,
            String scientificName,
            String description,
            @Nullable Double lat,
            @Nullable Double lng,
            String notes,
            @Nullable Long observedAtMillis,
            @Nullable String locationName,
            @Nullable String station,
            @Nullable String timeOfArrival,
            @Nullable Integer numberOfIndividuals,
            @Nullable String modeOfObservation,
            @Nullable String startTime,
            @Nullable String endTime,
            @Nullable String lengthOfTransect,
            @Nullable String weatherCondition,
            @Nullable String elevationMasl,
            @Nullable String observer,
            boolean isNew,
            OpCallback cb
    ) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) {
            cb.onError("You must be signed in.");
            return;
        }

        String docId = id != null ? id : FirebaseFirestore.getInstance().collection(COLLECTION).document().getId();
        long now = System.currentTimeMillis();

        // Derive a stable speciesKey when commonName matches known catalog labels.
        String speciesKey = "";
        try {
            SpeciesCatalog catalog = new SpeciesCatalog(context);
            speciesKey = catalog.resolveKeyFromScanLabel(commonName);
        } catch (Exception ignored) {
            speciesKey = "";
        }

        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", u.getUid());
        data.put("ownerEmail", u.getEmail());
        // Store a stable display name so admin lists can show full name without extra lookups.
        try {
            String displayName = new SessionManager(context).getDisplayName();
            data.put("ownerName", displayName != null ? displayName : "");
        } catch (Exception ignored) {
            data.put("ownerName", "");
        }
        data.put("speciesKey", speciesKey);
        data.put("photoUrl", photoUrl);
        data.put("commonName", commonName);
        data.put("scientificName", scientificName);
        data.put("description", description);
        data.put("latitude", lat);
        data.put("longitude", lng);
        data.put("notes", notes);
        data.put("locationName", locationName);
        data.put("station", station);
        data.put("timeOfArrival", timeOfArrival);
        data.put("numberOfIndividuals", numberOfIndividuals);
        data.put("modeOfObservation", modeOfObservation);
        data.put("startTime", startTime);
        data.put("endTime", endTime);
        data.put("lengthOfTransect", lengthOfTransect);
        data.put("weatherCondition", weatherCondition);
        data.put("elevationMasl", elevationMasl);
        data.put("observer", observer);
        if (id == null || isNew) data.put("createdAt", now);
        data.put("updatedAt", now);
        if (isNew) {
            long obs = observedAtMillis != null ? observedAtMillis : now;
            data.put("observedAt", obs);
        } else if (observedAtMillis != null) {
            data.put("observedAt", observedAtMillis);
        }

        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(docId)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> cb.onSuccess())
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    public static void adminUpdate(
            String id,
            String commonName,
            String scientificName,
            String description,
            @Nullable Double lat,
            @Nullable Double lng,
            String notes,
            @Nullable Long observedAtMillis,
            @Nullable String locationName,
            @Nullable String station,
            @Nullable String timeOfArrival,
            @Nullable Integer numberOfIndividuals,
            @Nullable String modeOfObservation,
            @Nullable String startTime,
            @Nullable String endTime,
            @Nullable String lengthOfTransect,
            @Nullable String weatherCondition,
            @Nullable String elevationMasl,
            @Nullable String observer,
            OpCallback cb
    ) {
        long now = System.currentTimeMillis();
        Map<String, Object> data = new HashMap<>();
        data.put("commonName", commonName);
        data.put("scientificName", scientificName);
        data.put("description", description);
        data.put("latitude", lat);
        data.put("longitude", lng);
        data.put("notes", notes);
        data.put("locationName", locationName);
        data.put("station", station);
        data.put("timeOfArrival", timeOfArrival);
        data.put("numberOfIndividuals", numberOfIndividuals);
        data.put("modeOfObservation", modeOfObservation);
        data.put("startTime", startTime);
        data.put("endTime", endTime);
        data.put("lengthOfTransect", lengthOfTransect);
        data.put("weatherCondition", weatherCondition);
        data.put("elevationMasl", elevationMasl);
        data.put("observer", observer);
        data.put("updatedAt", now);
        if (observedAtMillis != null) data.put("observedAt", observedAtMillis);

        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(id)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> cb.onSuccess())
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    public static void delete(String id, OpCallback cb) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(id)
                .delete()
                .addOnSuccessListener(unused -> cb.onSuccess())
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    /** Updates {@code photoUrl} after a background upload (merge). */
    public static void patchPhotoUrl(String docId, String photoUrl, OpCallback cb) {
        if (docId == null || docId.trim().isEmpty()) {
            cb.onError("Missing capture id.");
            return;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("photoUrl", photoUrl != null ? photoUrl : "");
        data.put("updatedAt", System.currentTimeMillis());
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(docId)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> cb.onSuccess())
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    /**
     * Uploads a capture photo. If Cloudinary is configured ({@link CloudinaryConfig}), uses Cloudinary;
     * otherwise uses Firebase Storage.
     */
    public static void uploadPhoto(Context context, Uri localUri, String ownerUid, String docId, UploadCallback cb) {
        if (localUri == null) {
            cb.onError("No photo selected.");
            return;
        }
        if (ownerUid == null || ownerUid.trim().isEmpty()) {
            cb.onError("Missing user.");
            return;
        }
        if (docId == null || docId.trim().isEmpty()) {
            cb.onError("Missing capture id.");
            return;
        }

        if (CloudinaryConfig.isConfigured()) {
            CloudinaryUploader.uploadImage(context.getApplicationContext(), localUri,
                    CloudinaryFolders.CAPTURES, cb);
            return;
        }

        StorageReference ref = FirebaseStorage.getInstance()
                .getReference()
                .child("captures")
                .child(ownerUid)
                .child(docId + ".jpg");

        ref.putFile(localUri)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        if (e != null) throw e;
                        throw new RuntimeException("Upload failed.");
                    }
                    return ref.getDownloadUrl();
                })
                .addOnSuccessListener(uri -> cb.onSuccess(uri != null ? uri.toString() : ""))
                .addOnFailureListener(e -> cb.onError(msg(e)));
    }

    private static List<CaptureItem> mapList(List<DocumentSnapshot> docs) {
        List<CaptureItem> out = new ArrayList<>();
        for (DocumentSnapshot d : docs) {
            Long individualsL = d.getLong("numberOfIndividuals");
            Integer individuals = individualsL != null ? individualsL.intValue() : null;
            out.add(new CaptureItem(
                    d.getId(),
                    safe(d.getString("ownerUid")),
                    safe(d.getString("ownerName")),
                    safe(d.getString("ownerEmail")),
                    safe(d.getString("speciesKey")),
                    safe(d.getString("photoUrl")),
                    safe(d.getString("commonName")),
                    safe(d.getString("scientificName")),
                    safe(d.getString("description")),
                    d.getDouble("latitude"),
                    d.getDouble("longitude"),
                    safe(d.getString("notes")),
                    safe(d.getString("locationName")),
                    safe(d.getString("station")),
                    safe(d.getString("timeOfArrival")),
                    individuals,
                    safe(d.getString("modeOfObservation")),
                    safe(d.getString("startTime")),
                    safe(d.getString("endTime")),
                    safe(d.getString("lengthOfTransect")),
                    safe(d.getString("weatherCondition")),
                    safe(d.getString("elevationMasl")),
                    safe(d.getString("observer")),
                    d.getLong("createdAt") != null ? d.getLong("createdAt") : 0L,
                    d.getLong("updatedAt") != null ? d.getLong("updatedAt") : 0L,
                    d.getLong("observedAt") != null ? d.getLong("observedAt") : 0L
            ));
        }
        return out;
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private static String msg(Exception e) {
        return e != null && e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Request failed.";
    }
}

