package com.example.species;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * One historical observation point from BMS / PAMB (or similar), stored locally and synced from Firestore.
 * {@code speciesKey} must match a key in {@code class_descriptions.json} (same strings as {@code labels.txt} class names).
 */
public final class BmsHistoricalRecord {

    private final String recordId;
    private final String speciesKey;
    private final double latitude;
    private final double longitude;
    @Nullable
    private final String year;
    @Nullable
    private final String semester;
    @Nullable
    private final String station;
    /** Time of arrival at station / observation (free text, e.g. 1:10 pm). */
    @Nullable
    private final String timeOfArrival;
    @Nullable
    private final String modeOfObservation;
    @Nullable
    private final Integer count;
    @Nullable
    private final String site;
    @Nullable
    private final String barangay;
    @Nullable
    private final String elevationMasl;
    @Nullable
    private final String notes;
    @NonNull
    private final String sourceLabel;

    public BmsHistoricalRecord(
            String recordId,
            String speciesKey,
            double latitude,
            double longitude,
            @Nullable String year,
            @Nullable String semester,
            @Nullable String station,
            @Nullable String timeOfArrival,
            @Nullable String modeOfObservation,
            @Nullable Integer count,
            @Nullable String site,
            @Nullable String barangay,
            @Nullable String elevationMasl,
            @Nullable String notes,
            @NonNull String sourceLabel
    ) {
        this.recordId = recordId != null ? recordId : "";
        this.speciesKey = speciesKey != null ? speciesKey : "";
        this.latitude = latitude;
        this.longitude = longitude;
        this.year = year;
        this.semester = semester;
        this.station = station;
        this.timeOfArrival = timeOfArrival;
        this.modeOfObservation = modeOfObservation;
        this.count = count;
        this.site = site;
        this.barangay = barangay;
        this.elevationMasl = elevationMasl;
        this.notes = notes;
        this.sourceLabel = sourceLabel.isEmpty() ? "BMS / PAMB" : sourceLabel;
    }

    public String getRecordId() {
        return recordId;
    }

    public String getSpeciesKey() {
        return speciesKey;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    @Nullable
    public String getYear() {
        return year;
    }

    @Nullable
    public String getSemester() {
        return semester;
    }

    @Nullable
    public String getStation() {
        return station;
    }

    @Nullable
    public String getTimeOfArrival() {
        return timeOfArrival;
    }

    @Nullable
    public String getModeOfObservation() {
        return modeOfObservation;
    }

    @Nullable
    public Integer getCount() {
        return count;
    }

    @Nullable
    public String getSite() {
        return site;
    }

    @Nullable
    public String getBarangay() {
        return barangay;
    }

    @Nullable
    public String getElevationMasl() {
        return elevationMasl;
    }

    @Nullable
    public String getNotes() {
        return notes;
    }

    @NonNull
    public String getSourceLabel() {
        return sourceLabel;
    }
}
