package com.example.species;

import android.content.Context;

import com.google.firebase.FirebaseApp;

public final class FirebaseAvailability {
    private FirebaseAvailability() {
    }

    public static boolean isConfigured(Context context) {
        try {
            if (!FirebaseApp.getApps(context).isEmpty()) {
                return true;
            }
            return FirebaseApp.initializeApp(context) != null;
        } catch (Exception ignored) {
            return false;
        }
    }
}
