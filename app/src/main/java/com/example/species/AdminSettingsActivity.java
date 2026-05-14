package com.example.species;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AdminSettingsActivity extends AppCompatActivity {
    private SessionManager sessionManager;
    private TextView tvSyncStatus;
    private TextView tvSyncProvider;
    private TextView tvLastProfileSync;
    private TextView tvSyncAccountLine;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_settings);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        sessionManager = new SessionManager(this);
        if (!sessionManager.isSpeciesManager()) {
            openDashboard();
            return;
        }

        AdminBottomNavHelper.setup(this, R.id.nav_admin_settings);

        findViewById(R.id.btnBackAdminSettings).setOnClickListener(v -> finish());

        tvSyncStatus = findViewById(R.id.tvSyncStatus);
        tvSyncProvider = findViewById(R.id.tvSyncProvider);
        tvLastProfileSync = findViewById(R.id.tvLastProfileSync);
        tvSyncAccountLine = findViewById(R.id.tvSyncAccountLine);

        MaterialCardView cardManageSpeciesText = findViewById(R.id.cardManageSpeciesText);
        MaterialCardView cardAbout = findViewById(R.id.cardAboutApp);
        MaterialCardView cardDeveloper = findViewById(R.id.cardDeveloperInfo);
        MaterialCardView cardLogout = findViewById(R.id.cardLogout);

        if (cardManageSpeciesText != null) {
            cardManageSpeciesText.setOnClickListener(v -> startActivity(new Intent(this, AdminSpeciesActivity.class)));
        }
        cardAbout.setOnClickListener(v -> startActivity(new Intent(this, about.class)));
        cardDeveloper.setOnClickListener(v -> startActivity(new Intent(this, developer.class)));
        cardLogout.setOnClickListener(v -> performLogout());

        bindSyncStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sessionManager.isSpeciesManager()) {
            openDashboard();
            return;
        }
        bindSyncStatus();
    }

    private void bindSyncStatus() {
        boolean online = NetworkAvailability.isOnline(this);
        boolean firebaseReady = FirebaseAvailability.isConfigured(this);
        boolean usingFirebaseSession = SessionManager.PROVIDER_FIREBASE.equals(sessionManager.getProvider());

        tvSyncStatus.setText(online ? "Online (Firebase sync enabled)" : "Offline (Local only)");
        tvSyncProvider.setText("Provider: " + sessionManager.getProvider());

        if (tvSyncAccountLine != null) {
            String name = sessionManager.getDisplayName();
            String email = sessionManager.getEmail();
            String who = (name != null && !name.trim().isEmpty()) ? name.trim() : "Admin";
            if (email != null && !email.trim().isEmpty()) {
                tvSyncAccountLine.setText("Signed in as " + who + " (" + email.trim() + ")");
            } else {
                tvSyncAccountLine.setText("Signed in as " + who);
            }
        }

        long lastSyncAt = sessionManager.getLastProfileSyncAt();
        if (lastSyncAt <= 0L) {
            tvLastProfileSync.setText("Last profile sync: never");
        } else {
            String formatted = new SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault())
                    .format(new Date(lastSyncAt));
            tvLastProfileSync.setText("Last profile sync: " + formatted);
        }

        View syncDot = findViewById(R.id.syncDot);
        if (syncDot != null) {
            if (online && firebaseReady && usingFirebaseSession) {
                syncDot.setBackgroundResource(R.drawable.bg_sync_dot_green);
            } else if (online) {
                syncDot.setBackgroundResource(R.drawable.bg_sync_dot_amber);
            } else {
                syncDot.setBackgroundResource(R.drawable.bg_sync_dot_red);
            }
        }
    }

    private void performLogout() {
        if (FirebaseAvailability.isConfigured(this)) {
            FirebaseAuth.getInstance().signOut();
        }

        sessionManager.clearSession();

        Intent intent = new Intent(this, login.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void openDashboard() {
        Intent intent = new Intent(this, dashboard.class);
        startActivity(intent);
        finish();
    }
}
