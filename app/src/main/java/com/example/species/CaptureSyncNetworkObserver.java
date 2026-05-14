package com.example.species;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;

import androidx.annotation.NonNull;

/**
 * When connectivity becomes available, runs pending capture sync and scan sync once per callback.
 * <p>
 * Registered from {@link SpeciesApplication}: avoids scattering connectivity glue across Activities.
 * Safe if Firebase/user isn't ready — repositories early-return.
 */
public final class CaptureSyncNetworkObserver {

    private static boolean registered;

    private CaptureSyncNetworkObserver() {}

    /** Idempotent; safe to call once from {@link android.app.Application#onCreate()}. */
    public static synchronized void register(@NonNull Context appContext) {
        Context app = appContext.getApplicationContext();
        if (registered) return;

        ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;

        cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                OfflineCapturesRepository.syncBestEffort(app);
                UserScansRepository.syncBestEffort(app);
            }
        });
        registered = true;
    }
}
