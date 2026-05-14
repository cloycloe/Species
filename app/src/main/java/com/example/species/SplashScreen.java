package com.example.species;

import android.content.SharedPreferences;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;

public class SplashScreen extends AppCompatActivity {

    private static final int SPLASH_DELAY = 900;
    private static final String PREFS = "species_prefs";
    private static final String KEY_ONBOARDING_SEEN = "onboarding_seen";
    private static final String KEY_ONBOARDING_VERSION = "onboarding_version";
    /** Increment this to show onboarding once again after updates. */
    private static final int CURRENT_ONBOARDING_VERSION = 2;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        androidx.core.splashscreen.SplashScreen splashScreen =
                androidx.core.splashscreen.SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        final long startTime = android.os.SystemClock.uptimeMillis();
        splashScreen.setKeepOnScreenCondition(() ->
                android.os.SystemClock.uptimeMillis() - startTime < SPLASH_DELAY);

        // Seed + best-effort background sync of historical records so user
        // screens get admin-added entries automatically.
        HistoricalRecordsRepository.ensureSeeded(this);
        HistoricalRecordsRepository.syncFromCloud(this, null);
        // Pull admin-edited species text overrides (safe: display-only).
        if (FirebaseAvailability.isConfigured(this)) {
            SpeciesOverridesRepository.syncToCache(this, null);
        }

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            SessionManager sessionManager = new SessionManager(this);
            boolean hasFirebaseUser = FirebaseAvailability.isConfigured(this)
                    && FirebaseAuth.getInstance().getCurrentUser() != null;

            // Onboarding should not interrupt an active session.
            // Versioned so we can re-show after updates if needed.
            if (!hasSeenOnboarding() && !sessionManager.hasActiveSession() && !hasFirebaseUser) {
                openOnboarding();
                return;
            }

            if (SessionManager.PROVIDER_FIREBASE.equals(sessionManager.getProvider())) {
                if (!hasFirebaseUser && sessionManager.hasActiveSession()) {
                    sessionManager.clearSession();
                    openLogin();
                    return;
                }
                if (hasFirebaseUser) {
                    restoreFirebaseSession();
                    return;
                }
            }

            if (sessionManager.hasActiveSession()) {
                openHomeForRole(sessionManager.getRole());
            } else if (hasFirebaseUser) {
                restoreFirebaseSession();
            } else {
                openLogin();
            }
        }, SPLASH_DELAY);
    }

    private boolean hasSeenOnboarding() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean seenFlag = sp.getBoolean(KEY_ONBOARDING_SEEN, false);
        int seenVersion = sp.getInt(KEY_ONBOARDING_VERSION, 0);
        return seenFlag && seenVersion >= CURRENT_ONBOARDING_VERSION;
    }

    private void openOnboarding() {
        Intent intent = new Intent(SplashScreen.this, OnboardingActivity.class);
        startActivity(intent);
        finish();
    }

    private void restoreFirebaseSession() {
        new AuthManager(this).refreshActiveSession(new AuthManager.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                openHomeForRole(user.getRole());
            }

            @Override
            public void onError(String message) {
                SessionManager sessionManager = new SessionManager(SplashScreen.this);
                if (sessionManager.hasActiveSession()) {
                    openHomeForRole(sessionManager.getRole());
                } else {
                    openLogin();
                }
            }
        });
    }

    private void openDashboard() {
        Intent intent = new Intent(SplashScreen.this, dashboard.class);
        startActivity(intent);
        finish();
    }

    private void openAdminPanel() {
        Intent intent = new Intent(SplashScreen.this, AdminPanel.class);
        startActivity(intent);
        finish();
    }

    private void openHomeForRole(String role) {
        if (UserRoles.canManageSpecies(role)) {
            openAdminPanel();
        } else {
            openDashboard();
        }
    }

    private void openLogin() {
        Intent intent = new Intent(SplashScreen.this, login.class);
        startActivity(intent);
        finish();
    }
}