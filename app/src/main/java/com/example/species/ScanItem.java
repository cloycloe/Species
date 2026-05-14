package com.example.species;

public class ScanItem {
    private int id;
    private String imagePath;
    private String speciesName;
    private String scanDate;
    private String notes;
    private Double latitude;
    private Double longitude;
    private int syncState;
    private long lastSyncAt;

    public ScanItem(int id, String imagePath, String speciesName, String scanDate, String notes) {
        this(id, imagePath, speciesName, scanDate, notes, null, null, DatabaseHelper.SCAN_SYNC_PENDING, 0L);
    }

    public ScanItem(int id, String imagePath, String speciesName, String scanDate, String notes, Double latitude, Double longitude) {
        this(id, imagePath, speciesName, scanDate, notes, latitude, longitude, DatabaseHelper.SCAN_SYNC_PENDING, 0L);
    }

    public ScanItem(int id,
                    String imagePath,
                    String speciesName,
                    String scanDate,
                    String notes,
                    Double latitude,
                    Double longitude,
                    int syncState,
                    long lastSyncAt) {
        this.id = id;
        this.imagePath = imagePath;
        this.speciesName = speciesName;
        this.scanDate = scanDate;
        this.notes = notes;
        this.latitude = latitude;
        this.longitude = longitude;
        this.syncState = syncState;
        this.lastSyncAt = lastSyncAt;
    }

    // Getters
    public int getId() {
        return id;
    }

    public String getImagePath() {
        return imagePath;
    }

    public String getSpeciesName() {
        return speciesName;
    }

    public String getScanDate() {
        return scanDate;
    }

    public String getNotes() {
        return notes;
    }

    // Setters
    public void setId(int id) {
        this.id = id;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public void setSpeciesName(String speciesName) {
        this.speciesName = speciesName;
    }

    public void setScanDate(String scanDate) {
        this.scanDate = scanDate;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public int getSyncState() {
        return syncState;
    }

    public void setSyncState(int syncState) {
        this.syncState = syncState;
    }

    public long getLastSyncAt() {
        return lastSyncAt;
    }

    public void setLastSyncAt(long lastSyncAt) {
        this.lastSyncAt = lastSyncAt;
    }
}