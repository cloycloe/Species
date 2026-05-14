package com.example.species;

import android.app.Application;

/**
 * Application entry point for cross-screen behaviors (network-triggered sync).
 * <p>
 * Do not add heavy work here; keep sync calls bounded (see respective repositories).
 */
public class SpeciesApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        CaptureSyncNetworkObserver.register(this);
        // Cold start: try once if device is already online.
        OfflineCapturesRepository.syncBestEffort(this);
        UserScansRepository.syncBestEffort(this);
    }
}
