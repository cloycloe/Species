package com.example.species;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.TextView;

/**
 * Small helper that updates a header status chip (pill) to reflect the
 * combined online/Firebase state. Keeps the look consistent across the
 * user Dashboard and Admin Panel.
 */
public final class SyncStatusBinder {
    private SyncStatusBinder() {
    }

    public static void bind(Context context, TextView chip) {
        if (chip == null || context == null) {
            return;
        }

        boolean online = NetworkAvailability.isOnline(context);
        boolean firebaseReady = FirebaseAvailability.isConfigured(context);
        String provider = new SessionManager(context).getProvider();
        boolean usingFirebaseSession = SessionManager.PROVIDER_FIREBASE.equals(provider);

        chip.setVisibility(View.VISIBLE);
        if (online && firebaseReady && usingFirebaseSession) {
            chip.setText("\u25CF Live");
            chip.setBackgroundResource(R.drawable.bg_status_chip_live);
            chip.setTextColor(Color.parseColor("#1F6B4F"));
        } else if (online) {
            chip.setText("\u25CF Online");
            chip.setBackgroundResource(R.drawable.bg_status_chip_warn);
            chip.setTextColor(Color.parseColor("#8A5A1F"));
        } else {
            chip.setText("\u25CF Offline");
            chip.setBackgroundResource(R.drawable.bg_status_chip_offline);
            chip.setTextColor(Color.parseColor("#5F5F5F"));
        }
    }
}
