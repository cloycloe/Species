package com.example.species;

import android.content.Context;

import java.util.List;

/**
 * BMS / PAMB historical points for the map and analytics.
 *
 * {@link #load(Context, SpeciesCatalog)} reads from the local SQLite cache
 * ({@link HistoricalRecordsRepository}). Records are filled by {@link HistoricalRecordsRepository#syncFromCloud}
 * (admins publish to Firestore; the app pulls on startup / map).
 */
public final class HistoricalObservationsLoader {

    private HistoricalObservationsLoader() {
    }

    /** Primary API: returns the current set of historical records (from SQLite). */
    public static List<BmsHistoricalRecord> load(Context context, SpeciesCatalog catalog) {
        return HistoricalRecordsRepository.getAll(context);
    }
}
