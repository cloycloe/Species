package com.example.species;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.view.GravityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.TextViewCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.drawerlayout.widget.DrawerLayout.DrawerListener;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.material.navigation.NavigationView;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class dashboard extends AppCompatActivity {
    private TextView welcomeText;
    private TextView tvRoleBadge;
    private TextView tvViewHistory;
    private ImageButton btnOpenDrawer;
    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private SessionManager sessionManager;
    private SwipeRefreshLayout swipeRefresh;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_dashboard);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        welcomeText = findViewById(R.id.welcomeText);
        tvRoleBadge = findViewById(R.id.tvRoleBadge);
        tvViewHistory = findViewById(R.id.tvViewHistory);
        btnOpenDrawer = findViewById(R.id.btnOpenDrawer);
        drawerLayout = findViewById(R.id.drawerLayout);
        navigationView = findViewById(R.id.navigationView);
        swipeRefresh = findViewById(R.id.swipeRefreshDashboard);
        sessionManager = new SessionManager(this);
        if (sessionManager.isSpeciesManager()) {
            openAdminPanel();
            return;
        }
        BottomNavHelper.setup(this, R.id.nav_dashboard);

        bindSessionState();

        if (navigationView != null) {
            navigationView.setNavigationItemSelectedListener(item -> handleDrawerItem(item, drawerLayout));
        }

        loadDashboardOverview();

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(() -> {
                loadDashboardOverview();
                // Auto-sync in background.
                HistoricalRecordsRepository.syncFromCloud(this, null);
                if (FirebaseAvailability.isConfigured(this)) {
                    SpeciesOverridesRepository.syncToCache(this, null);
                }
                swipeRefresh.setRefreshing(false);
            });
        }

        tvViewHistory.setOnClickListener(v -> openHistoryWithMotion());
        // Settings is a dedicated screen (not in bottom nav).
        btnOpenDrawer.setOnClickListener(v -> {
            startActivity(new Intent(dashboard.this, SettingsActivity.class));
            // Normal forward navigation: shared-axis horizontal
            overridePendingTransition(R.anim.shared_axis_x_enter, R.anim.shared_axis_x_exit);
        });

        // Retire the old drawer UX: lock it closed and hide the panel.
        if (drawerLayout != null) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        }
        if (navigationView != null) {
            navigationView.setVisibility(View.GONE);
        }
    }

    private void openHistoryWithMotion() {
        Intent intent = new Intent(dashboard.this, history.class);
        startActivity(intent);
        overridePendingTransition(R.anim.shared_axis_x_enter, R.anim.shared_axis_x_exit);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sessionManager != null && sessionManager.isSpeciesManager()) {
            openAdminPanel();
            return;
        }
        bindSessionState();
        refreshFirebaseProfile();
        loadDashboardOverview();
        // Auto-sync in background (no visible chip).
        HistoricalRecordsRepository.syncFromCloud(this, null);
        if (FirebaseAvailability.isConfigured(this)) {
            SpeciesOverridesRepository.syncToCache(this, null);
        }
        if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
    }

    private void bindSessionState() {
        String displayName = sessionManager.getDisplayName();
        String email = sessionManager.getEmail();
        String role = sessionManager.getRole();

        // Keep brand in the header, move greeting into subtitle. Role badge is
        // intentionally hidden here and shown inside the nav drawer instead.
        welcomeText.setText("HAMITREKSCAN");
        tvRoleBadge.setVisibility(View.GONE);

        TextView subtitleText = findViewById(R.id.subtitleText);
        if (subtitleText != null) {
            if (displayName != null && !displayName.equals("there")) {
                subtitleText.setText("Hi " + displayName + "! Overview of your field tools and biodiversity monitoring workflow.");
            } else {
                subtitleText.setText("Overview of your field tools and biodiversity monitoring workflow.");
            }
        }

        if (navigationView == null) {
            return;
        }

        View headerView = navigationView.getHeaderView(0);
        TextView tvDrawerTitle = headerView.findViewById(R.id.tvDrawerTitle);
        TextView tvDrawerSubtitle = headerView.findViewById(R.id.tvDrawerSubtitle);
        TextView tvDrawerAccountName = headerView.findViewById(R.id.tvDrawerAccountName);
        TextView tvDrawerAccountEmail = headerView.findViewById(R.id.tvDrawerAccountEmail);
        TextView tvDrawerAccountRole = headerView.findViewById(R.id.tvDrawerAccountRole);

        tvDrawerTitle.setText("Project Tools");
        tvDrawerSubtitle.setText("Manage app info, species records, and developer details.");

        if (tvDrawerAccountName != null) {
            tvDrawerAccountName.setText(displayName);
        }
        if (tvDrawerAccountEmail != null) {
            tvDrawerAccountEmail.setText(email != null && !email.trim().isEmpty() ? email : "");
            tvDrawerAccountEmail.setVisibility(
                    email != null && !email.trim().isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (tvDrawerAccountRole != null) {
            if (UserRoles.canManageSpecies(role)) {
                tvDrawerAccountRole.setText("ADMIN");
                tvDrawerAccountRole.setBackgroundResource(R.drawable.bg_role_badge_admin);
                tvDrawerAccountRole.setTextColor(getColor(R.color.white));
            } else {
                tvDrawerAccountRole.setText("USER");
                tvDrawerAccountRole.setBackgroundResource(R.drawable.bg_role_badge_user);
                tvDrawerAccountRole.setTextColor(getColor(R.color.warning_text));
            }
        }

        navigationView.getMenu()
                .findItem(R.id.menu_admin_panel)
                .setVisible(sessionManager.isSpeciesManager());
        navigationView.getMenu()
                .findItem(R.id.menu_update_species)
                .setVisible(sessionManager.isSpeciesManager());
    }

    private void refreshFirebaseProfile() {
        if (!SessionManager.PROVIDER_FIREBASE.equals(sessionManager.getProvider())
                || !FirebaseAvailability.isConfigured(this)) {
            return;
        }

        new AuthManager(this).refreshActiveSession(new AuthManager.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                if (UserRoles.canManageSpecies(user.getRole())) {
                    openAdminPanel();
                    return;
                }
                bindSessionState();
            }

            @Override
            public void onError(String message) {
                // Keep the cached offline session if Firestore is unreachable.
            }
        });
    }

    private void openAdminPanel() {
        Intent intent = new Intent(this, AdminPanel.class);
        startActivity(intent);
        finish();
    }

    private void loadDashboardOverview() {
        TextView tvSummaryTotalScans = findViewById(R.id.tvSummaryTotalScans);
        TextView tvSummaryMappedScans = findViewById(R.id.tvSummaryMappedScans);
        TextView tvSummaryTopSpecies = findViewById(R.id.tvSummaryTopSpecies);
        LinearLayout containerRecentScans = findViewById(R.id.containerRecentScans);
        TextView tvRecentEmpty = findViewById(R.id.tvRecentEmpty);

        DatabaseHelper dbHelper = new DatabaseHelper(this);
        List<ScanItem> allScans = dbHelper.getAllScans();

        tvSummaryTotalScans.setText(String.valueOf(allScans.size()));

        int mappedCount = 0;
        Map<String, Integer> countBySpecies = new HashMap<>();
        for (ScanItem scan : allScans) {
            if (scan.getLatitude() != null && scan.getLongitude() != null) {
                mappedCount++;
            }
            String species = scan.getSpeciesName();
            if (species == null || species.trim().isEmpty()) {
                species = "Unknown";
            }
            countBySpecies.put(species, countBySpecies.getOrDefault(species, 0) + 1);
        }

        // Repurposed stat: show captured species count (user documented captures).
        tvSummaryMappedScans.setText("0");
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) {
            CapturesRepository.listForUser(u.getUid(), new CapturesRepository.ListCallback() {
                @Override public void onSuccess(List<CaptureItem> items) {
                    runOnUiThread(() -> tvSummaryMappedScans.setText(String.valueOf(items != null ? items.size() : 0)));
                }
                @Override public void onError(String message) {
                    // Keep at 0 on error.
                }
            });
        }
        tvSummaryTopSpecies.setText(buildTopSpeciesSummary(countBySpecies, allScans.size()));

        containerRecentScans.removeAllViews();
        if (allScans.isEmpty()) {
            tvRecentEmpty.setVisibility(View.VISIBLE);
            return;
        }

        tvRecentEmpty.setVisibility(View.GONE);
        int previewCount = Math.min(3, allScans.size());
        for (int i = 0; i < previewCount; i++) {
            containerRecentScans.addView(createRecentScanRow(allScans.get(i), i < previewCount - 1));
        }
    }

    private String buildTopSpeciesSummary(Map<String, Integer> countBySpecies, int totalScans) {
        if (totalScans == 0 || countBySpecies.isEmpty()) {
            return "No saved records yet. Use Scan to start building field observations.";
        }

        String topSpecies = null;
        int topCount = 0;
        for (Map.Entry<String, Integer> entry : countBySpecies.entrySet()) {
            if (entry.getValue() > topCount) {
                topSpecies = entry.getKey();
                topCount = entry.getValue();
            }
        }

        if (topSpecies == null) {
            return "No saved records yet. Use Scan to start building field observations.";
        }

        return "Most recorded: " + topSpecies + " (" + topCount + " of " + totalScans + " scans)";
    }

    private View createRecentScanRow(ScanItem scan, boolean showDivider) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(4));

        CardView imageCard = new CardView(this);
        LinearLayout.LayoutParams imageCardParams = new LinearLayout.LayoutParams(dp(82), dp(82));
        imageCard.setLayoutParams(imageCardParams);
        imageCard.setRadius(dp(18));
        imageCard.setCardElevation(0);
        imageCard.setCardBackgroundColor(getColor(R.color.green_surface_alt));

        ImageView thumbnailView = new ImageView(this);
        thumbnailView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));
        thumbnailView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnailView.setImageResource(R.drawable.hmslogo2);
        imageCard.addView(thumbnailView);
        loadImageIntoView(scan.getImagePath(), thumbnailView);

        TextView speciesView = new TextView(this);
        speciesView.setText(getDisplaySpeciesName(scan));
        speciesView.setTextColor(getColor(R.color.text_primary));
        speciesView.setTextSize(17);
        speciesView.setTypeface(Typeface.DEFAULT_BOLD);

        TextView dateView = new TextView(this);
        dateView.setText(formatDate(scan.getScanDate()));
        dateView.setTextColor(getColor(R.color.green_primary));
        dateView.setTextSize(12);
        dateView.setTypeface(Typeface.DEFAULT_BOLD);

        TextView notesView = new TextView(this);
        notesView.setText(getDisplayNotes(scan));
        notesView.setTextColor(getColor(R.color.text_secondary));
        notesView.setTextSize(13);
        notesView.setPadding(0, dp(4), 0, 0);

        TextView locationView = new TextView(this);
        locationView.setText(getLocationSummary(scan));
        locationView.setTextColor(getColor(R.color.accent_warm));
        locationView.setTextSize(12);
        locationView.setTypeface(Typeface.DEFAULT_BOLD);
        locationView.setPadding(0, dp(6), 0, 0);
        locationView.setCompoundDrawablePadding(dp(6));
        locationView.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_location_pin, 0, 0, 0);
        TextViewCompat.setCompoundDrawableTintList(
                locationView,
                ColorStateList.valueOf(getColor(R.color.accent_warm))
        );

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textColumnParams = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        );
        textColumnParams.setMarginStart(dp(14));
        textColumn.setLayoutParams(textColumnParams);
        textColumn.addView(speciesView);
        textColumn.addView(dateView);
        textColumn.addView(notesView);
        textColumn.addView(locationView);

        row.addView(imageCard);
        row.addView(textColumn);
        wrapper.addView(row);

        if (showDivider) {
            View divider = new View(this);
            LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(1)
            );
            dividerParams.topMargin = dp(10);
            dividerParams.bottomMargin = dp(10);
            divider.setLayoutParams(dividerParams);
            divider.setBackgroundColor(getColor(R.color.stroke_soft));
            wrapper.addView(divider);
        }

        return wrapper;
    }

    private void loadImageIntoView(String imagePath, ImageView imageView) {
        if (imagePath == null || imagePath.isEmpty()) {
            return;
        }

        try {
            if (!imagePath.startsWith("content://") && !imagePath.startsWith("file://")) {
                Bitmap bitmap = BitmapFactory.decodeFile(imagePath);
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap);
                    return;
                }
            }

            Uri imageUri;
            if (imagePath.startsWith("file://") || imagePath.startsWith("content://")) {
                imageUri = Uri.parse(imagePath);
            } else {
                imageUri = Uri.fromFile(new File(imagePath));
            }

            InputStream inputStream = getContentResolver().openInputStream(imageUri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            if (bitmap != null) {
                imageView.setImageBitmap(bitmap);
            }
            if (inputStream != null) {
                inputStream.close();
            }
        } catch (FileNotFoundException e) {
            try {
                File imageFile = new File(imagePath);
                if (imageFile.exists()) {
                    Bitmap bitmap = BitmapFactory.decodeFile(imagePath);
                    if (bitmap != null) {
                        imageView.setImageBitmap(bitmap);
                    }
                }
            } catch (Exception ignored) {
            }
        } catch (Exception ignored) {
        }
    }

    private String getDisplaySpeciesName(ScanItem scan) {
        String species = scan.getSpeciesName();
        if (species == null || species.trim().isEmpty()) {
            return "Unknown Species";
        }
        return species.trim();
    }

    private String getDisplayNotes(ScanItem scan) {
        String notes = scan.getNotes();
        if (notes == null || notes.trim().isEmpty()) {
            return "No notes added yet.";
        }
        String cleaned = notes.trim();
        return cleaned.length() > 90 ? cleaned.substring(0, 87) + "..." : cleaned;
    }

    private String formatDate(String scanDate) {
        try {
            long timestamp = Long.parseLong(scanDate);
            return new SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
                    .format(timestamp);
        } catch (Exception e) {
            return "Unknown date";
        }
    }

    private String getLocationSummary(ScanItem scan) {
        if (scan.getLatitude() == null || scan.getLongitude() == null) {
            return "No saved location";
        }
        return String.format(
                Locale.getDefault(),
                "Lat %.5f, Lon %.5f",
                scan.getLatitude(),
                scan.getLongitude()
        );
    }

    private boolean handleDrawerItem(MenuItem item, DrawerLayout drawerLayout) {
        int itemId = item.getItemId();
        Intent intent = null;

        if (itemId == R.id.menu_about) {
            intent = new Intent(this, about.class);
        } else if (itemId == R.id.menu_admin_panel) {
            if (!new SessionManager(this).isSpeciesManager()) {
                drawerLayout.closeDrawer(GravityCompat.START);
                Toast.makeText(this, "Admin access is required for Admin Panel.", Toast.LENGTH_SHORT).show();
                return true;
            }
            intent = new Intent(this, AdminPanel.class);
        } else if (itemId == R.id.menu_update_species) {
            if (!new SessionManager(this).isSpeciesManager()) {
                drawerLayout.closeDrawer(GravityCompat.START);
                Toast.makeText(this, "Admin access is required for Update Species.", Toast.LENGTH_SHORT).show();
                return true;
            }
            intent = new Intent(this, update.class);
        } else if (itemId == R.id.menu_developer) {
            intent = new Intent(this, developer.class);
        } else if (itemId == R.id.menu_logout) {
            performLogout();
            drawerLayout.closeDrawer(GravityCompat.START);
            return true;
        }

        drawerLayout.closeDrawer(GravityCompat.START);
        if (intent != null) {
            startActivity(intent);
            return true;
        }
        return false;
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

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}