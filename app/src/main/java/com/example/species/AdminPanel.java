package com.example.species;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class AdminPanel extends AppCompatActivity {

    private static final String[] DASH_YEAR_OPTIONS = {"All (2023+)", "2023", "2024", "2025"};
    private static final String[] DASH_SEM_OPTIONS = {"All semesters", "1st Sem", "2nd Sem"};

    private SessionManager sessionManager;

    private TextView tvAdminTitle;
    private TextView tvAdminSubtitle;
    private TextView tvTotalCaptured;
    private TextView tvTotalRecords;
    private TextView tvOpenRecords;
    private SwipeRefreshLayout swipeRefresh;

    private MaterialAutoCompleteTextView spinnerAdminDashSpecies;
    private MaterialAutoCompleteTextView spinnerAdminDashYear;
    private MaterialAutoCompleteTextView spinnerAdminDashSem;
    private com.google.android.material.switchmaterial.SwitchMaterial switchAdminDashHistorical;
    /** Display label → species key; "All Species" maps to null via sentinel lookup below. */
    private final Map<String, String> dashSpeciesLabelToKey = new LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_panel);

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

        tvAdminTitle = findViewById(R.id.tvAdminTitle);
        tvAdminSubtitle = findViewById(R.id.tvAdminSubtitle);
        tvTotalCaptured = findViewById(R.id.tvTotalCaptured);
        tvTotalRecords = findViewById(R.id.tvTotalRecords);
        tvOpenRecords = findViewById(R.id.tvOpenRecords);
        swipeRefresh = findViewById(R.id.swipeRefreshAdminDashboard);

        spinnerAdminDashSpecies = findViewById(R.id.spinnerAdminDashSpecies);
        spinnerAdminDashYear = findViewById(R.id.spinnerAdminDashYear);
        spinnerAdminDashSem = findViewById(R.id.spinnerAdminDashSem);
        switchAdminDashHistorical = findViewById(R.id.switchAdminDashHistorical);

        AdminBottomNavHelper.setup(this, R.id.nav_admin_home);

        View.OnClickListener openRecords = v ->
                startActivity(new Intent(AdminPanel.this, AdminHistoricalActivity.class));
        if (tvOpenRecords != null) tvOpenRecords.setOnClickListener(openRecords);

        bindSessionState();
        bindAdminOverview();
        bindDashboardMapFilters();
        ensureDashboardProjectMap();

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(() -> {
                bindAdminOverview();
                refreshDashboardProjectMap();
                refreshFirebaseProfile();
                HistoricalRecordsRepository.syncFromCloud(this, null);
                if (FirebaseAvailability.isConfigured(this)) {
                    SpeciesOverridesRepository.syncToCache(this, null);
                }
                swipeRefresh.setRefreshing(false);
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sessionManager.isSpeciesManager()) {
            openDashboard();
            return;
        }

        bindSessionState();
        bindAdminOverview();
        ensureDashboardProjectMap();
        refreshFirebaseProfile();
        if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
    }

    private void bindSessionState() {
        tvAdminTitle.setText("Admin Dashboard");
        tvAdminSubtitle.setText("Protected tools for species management, project review, and admin-only actions.");
    }

    private void bindAdminOverview() {
        int recordCount = HistoricalRecordsRepository.getLocalCount(this);
        tvTotalRecords.setText(String.valueOf(recordCount));
        if (tvTotalCaptured != null) {
            tvTotalCaptured.setText(NetworkAvailability.isOnline(this) && FirebaseAvailability.isConfigured(this) ? "…" : "0");
        }

        if (NetworkAvailability.isOnline(this) && FirebaseAvailability.isConfigured(this)) {
            CapturesRepository.listAll(new CapturesRepository.ListCallback() {
                @Override
                public void onSuccess(List<CaptureItem> items) {
                    if (tvTotalCaptured != null) {
                        tvTotalCaptured.setText(String.valueOf(items != null ? items.size() : 0));
                    }
                }

                @Override
                public void onError(String message) {
                    if (tvTotalCaptured != null) {
                        tvTotalCaptured.setText("0");
                    }
                }
            });
        }
    }

    private void bindDashboardMapFilters() {
        if (spinnerAdminDashSpecies == null || spinnerAdminDashYear == null || spinnerAdminDashSem == null) {
            return;
        }

        SpeciesCatalog catalog = new SpeciesCatalog(this);
        List<BmsHistoricalRecord> allRecords = HistoricalObservationsLoader.load(this, catalog);

        LinkedHashSet<String> keySet = new LinkedHashSet<>();
        for (BmsHistoricalRecord r : allRecords) {
            if (r.getSpeciesKey() != null && !r.getSpeciesKey().trim().isEmpty()) {
                keySet.add(r.getSpeciesKey().trim().toLowerCase());
            }
        }

        dashSpeciesLabelToKey.clear();
        List<String> speciesLabels = new ArrayList<>();
        speciesLabels.add("All Species");
        for (String key : keySet) {
            String label = catalog.getDisplayName(key);
            String display = (label != null && !label.trim().isEmpty()) ? label.trim() : key;
            dashSpeciesLabelToKey.put(display, key);
            speciesLabels.add(display);
        }

        spinnerAdminDashSpecies.setAdapter(new ArrayAdapter<>(this, R.layout.item_dropdown, speciesLabels));
        spinnerAdminDashSpecies.setKeyListener(null);
        spinnerAdminDashSpecies.setText(speciesLabels.get(0), false);

        spinnerAdminDashYear.setAdapter(new ArrayAdapter<>(this, R.layout.item_dropdown, DASH_YEAR_OPTIONS));
        spinnerAdminDashYear.setKeyListener(null);
        spinnerAdminDashYear.setText(DASH_YEAR_OPTIONS[0], false);

        spinnerAdminDashSem.setAdapter(new ArrayAdapter<>(this, R.layout.item_dropdown, DASH_SEM_OPTIONS));
        spinnerAdminDashSem.setKeyListener(null);
        spinnerAdminDashSem.setText(DASH_SEM_OPTIONS[0], false);

        Runnable apply = this::applyDashboardMapFilters;
        spinnerAdminDashSpecies.setOnItemClickListener((p, v, pos, id) -> apply.run());
        spinnerAdminDashYear.setOnItemClickListener((p, v, pos, id) -> apply.run());
        spinnerAdminDashSem.setOnItemClickListener((p, v, pos, id) -> apply.run());
        if (switchAdminDashHistorical != null) {
            switchAdminDashHistorical.setOnCheckedChangeListener((buttonView, isChecked) -> apply.run());
        }
    }

    private void applyDashboardMapFilters() {
        Fragment raw = getSupportFragmentManager().findFragmentById(R.id.adminDashboardMapContainer);
        if (!(raw instanceof MapsFragment)) {
            return;
        }
        MapsFragment f = (MapsFragment) raw;

        String speciesLabel = spinnerAdminDashSpecies != null && spinnerAdminDashSpecies.getText() != null
                ? spinnerAdminDashSpecies.getText().toString().trim()
                : "";
        String speciesKey = speciesLabel.isEmpty() || "All Species".equalsIgnoreCase(speciesLabel)
                ? null
                : dashSpeciesLabelToKey.get(speciesLabel);

        String yearText = spinnerAdminDashYear != null && spinnerAdminDashYear.getText() != null
                ? spinnerAdminDashYear.getText().toString().trim()
                : "";
        String year = yearText.startsWith("All") ? null : yearText;

        String semText = spinnerAdminDashSem != null && spinnerAdminDashSem.getText() != null
                ? spinnerAdminDashSem.getText().toString().trim()
                : "";
        String semester = semText.startsWith("All") ? null : semText;

        boolean showHistoricalPins = switchAdminDashHistorical == null || switchAdminDashHistorical.isChecked();
        f.setMapFilters(speciesKey, year, semester, showHistoricalPins, true);
    }

    /** First load only — avoids resetting the map every time the activity resumes. */
    private void ensureDashboardProjectMap() {
        if (findViewById(R.id.adminDashboardMapContainer) == null) return;
        if (getSupportFragmentManager().findFragmentById(R.id.adminDashboardMapContainer) != null) {
            applyDashboardMapFilters();
            return;
        }
        replaceDashboardMapFragment();
        applyDashboardMapFilters();
    }

    /** Replace fragment so layers reload after pull-to-refresh (Firestore sync runs inside {@link MapsFragment}). */
    private void refreshDashboardProjectMap() {
        if (findViewById(R.id.adminDashboardMapContainer) == null) return;
        replaceDashboardMapFragment();
        applyDashboardMapFilters();
    }

    private void replaceDashboardMapFragment() {
        MapsFragment fragment = new MapsFragment();
        Bundle args = new Bundle();
        args.putBoolean(MapsFragment.ARG_EMBEDDED_IN_SCROLL, true);
        fragment.setArguments(args);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.adminDashboardMapContainer, fragment)
                .commitAllowingStateLoss();
        getSupportFragmentManager().executePendingTransactions();
    }

    private void refreshFirebaseProfile() {
        if (!SessionManager.PROVIDER_FIREBASE.equals(sessionManager.getProvider())
                || !FirebaseAvailability.isConfigured(this)) {
            return;
        }

        new AuthManager(this).refreshActiveSession(new AuthManager.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                if (!sessionManager.isSpeciesManager()) {
                    openDashboard();
                    return;
                }
                bindSessionState();
                bindAdminOverview();
            }

            @Override
            public void onError(String message) {
                // Keep cached session when Firestore is unreachable.
            }
        });
    }

    private void openDashboard() {
        Intent intent = new Intent(this, dashboard.class);
        startActivity(intent);
        finish();
    }
}
