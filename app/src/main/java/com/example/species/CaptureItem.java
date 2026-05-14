package com.example.species;

public class CaptureItem {
    private final String id;
    private final String ownerUid;
    private final String ownerName;
    private final String ownerEmail;
    private final String speciesKey;
    private final String photoUrl;
    private final String commonName;
    private final String scientificName;
    private final String description;
    private final Double latitude;
    private final Double longitude;
    private final String notes;
    // ---- BMS-style fields (optional) ----
    private final String locationName;
    private final String station;
    private final String timeOfArrival;
    private final Integer numberOfIndividuals;
    private final String modeOfObservation;
    private final String startTime;
    private final String endTime;
    private final String lengthOfTransect;
    private final String weatherCondition;
    private final String elevationMasl;
    private final String observer;
    private final long createdAt;
    private final long updatedAt;
    /** When the user says they saw the species; 0 = not set (use createdAt for display). */
    private final long observedAt;

    public CaptureItem(
            String id,
            String ownerUid,
            String ownerName,
            String ownerEmail,
            String speciesKey,
            String photoUrl,
            String commonName,
            String scientificName,
            String description,
            Double latitude,
            Double longitude,
            String notes,
            String locationName,
            String station,
            String timeOfArrival,
            Integer numberOfIndividuals,
            String modeOfObservation,
            String startTime,
            String endTime,
            String lengthOfTransect,
            String weatherCondition,
            String elevationMasl,
            String observer,
            long createdAt,
            long updatedAt,
            long observedAt
    ) {
        this.id = id;
        this.ownerUid = ownerUid;
        this.ownerName = ownerName;
        this.ownerEmail = ownerEmail;
        this.speciesKey = speciesKey;
        this.photoUrl = photoUrl;
        this.commonName = commonName;
        this.scientificName = scientificName;
        this.description = description;
        this.latitude = latitude;
        this.longitude = longitude;
        this.notes = notes;
        this.locationName = locationName;
        this.station = station;
        this.timeOfArrival = timeOfArrival;
        this.numberOfIndividuals = numberOfIndividuals;
        this.modeOfObservation = modeOfObservation;
        this.startTime = startTime;
        this.endTime = endTime;
        this.lengthOfTransect = lengthOfTransect;
        this.weatherCondition = weatherCondition;
        this.elevationMasl = elevationMasl;
        this.observer = observer;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.observedAt = observedAt;
    }

    public String getId() { return id; }
    public String getOwnerUid() { return ownerUid; }
    public String getOwnerName() { return ownerName; }
    public String getOwnerEmail() { return ownerEmail; }
    public String getSpeciesKey() { return speciesKey; }
    public String getPhotoUrl() { return photoUrl; }
    public String getCommonName() { return commonName; }
    public String getScientificName() { return scientificName; }
    public String getDescription() { return description; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public String getNotes() { return notes; }
    public String getLocationName() { return locationName; }
    public String getStation() { return station; }
    public String getTimeOfArrival() { return timeOfArrival; }
    public Integer getNumberOfIndividuals() { return numberOfIndividuals; }
    public String getModeOfObservation() { return modeOfObservation; }
    public String getStartTime() { return startTime; }
    public String getEndTime() { return endTime; }
    public String getLengthOfTransect() { return lengthOfTransect; }
    public String getWeatherCondition() { return weatherCondition; }
    public String getElevationMasl() { return elevationMasl; }
    public String getObserver() { return observer; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
    public long getObservedAt() { return observedAt; }
}

