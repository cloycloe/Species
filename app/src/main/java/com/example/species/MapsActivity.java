package com.example.species;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.view.View;
import android.widget.ImageView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MapsActivity extends AppCompatActivity {

    // Keep identical to Analytics historical filters.
    private static final String[] YEAR_OPTIONS = {"All (2023+)", "2023", "2024", "2025"};
    private static final String[] SEM_OPTIONS  = {"All semesters", "1st Sem", "2nd Sem"};

    private final Map<String, String> speciesLabelToKey = new LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_maps);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        SessionManager sessionManager = new SessionManager(this);
        View footerUser = findViewById(R.id.footerUserNav);
        View footerAdmin = findViewById(R.id.footerAdminNav);
        if (sessionManager.isSpeciesManager()) {
            if (footerUser != null) footerUser.setVisibility(View.GONE);
            if (footerAdmin != null) footerAdmin.setVisibility(View.VISIBLE);
            AdminBottomNavHelper.setup(this, R.id.nav_admin_home);
        } else {
            if (footerUser != null) footerUser.setVisibility(View.VISIBLE);
            if (footerAdmin != null) footerAdmin.setVisibility(View.GONE);
            BottomNavHelper.setup(this, R.id.nav_maps);
        }

        bindFiltersUi();

        // Load the MapsFragment
        if (savedInstanceState == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.map_container, new MapsFragment())
                    .commit();
        }
    }

    private void bindFiltersUi() {
        MaterialAutoCompleteTextView spinnerSpecies = findViewById(R.id.spinnerMapSpecies);
        MaterialAutoCompleteTextView spinnerYear = findViewById(R.id.spinnerMapYear);
        MaterialAutoCompleteTextView spinnerSemester = findViewById(R.id.spinnerMapSemester);
        com.google.android.material.switchmaterial.SwitchMaterial switchHistorical = findViewById(R.id.switchMapHistorical);
        View rowHeader = findViewById(R.id.rowMapFiltersHeader);
        View container = findViewById(R.id.containerMapFilters);
        ImageView chevron = findViewById(R.id.ivMapFiltersChevron);

        if (spinnerSpecies == null || spinnerYear == null || spinnerSemester == null) return;

        // Species dropdown: built dynamically from Historical dataset (same as Analytics).
        SpeciesCatalog catalog = new SpeciesCatalog(this);
        List<BmsHistoricalRecord> allRecords = HistoricalObservationsLoader.load(this, catalog);

        java.util.LinkedHashSet<String> keySet = new java.util.LinkedHashSet<>();
        for (BmsHistoricalRecord r : allRecords) {
            if (r.getSpeciesKey() != null && !r.getSpeciesKey().trim().isEmpty()) {
                keySet.add(r.getSpeciesKey().trim().toLowerCase());
            }
        }

        speciesLabelToKey.clear();
        List<String> labels = new ArrayList<>();
        labels.add("All Species");
        for (String key : keySet) {
            String label = catalog.getDisplayName(key);
            String display = (label != null && !label.trim().isEmpty()) ? label.trim() : key;
            speciesLabelToKey.put(display, key);
            labels.add(display);
        }

        spinnerSpecies.setAdapter(new ArrayAdapter<>(this, R.layout.item_dropdown, labels));
        spinnerSpecies.setText("All species", false);

        spinnerYear.setAdapter(new ArrayAdapter<>(this, R.layout.item_dropdown, YEAR_OPTIONS));
        spinnerYear.setText(YEAR_OPTIONS[0], false);

        spinnerSemester.setAdapter(new ArrayAdapter<>(this, R.layout.item_dropdown, SEM_OPTIONS));
        spinnerSemester.setText(SEM_OPTIONS[0], false);

        // Collapse/expand
        if (container != null) container.setVisibility(View.GONE);
        if (chevron != null) chevron.setRotation(180f); // point up when collapsed
        if (rowHeader != null) {
            rowHeader.setOnClickListener(v -> {
                boolean expanding = container != null && container.getVisibility() != View.VISIBLE;
                if (container != null) container.setVisibility(expanding ? View.VISIBLE : View.GONE);
                if (chevron != null) chevron.animate().rotation(expanding ? 0f : 180f).setDuration(160).start();
            });
        }

        Runnable apply = () -> {
            try {
                androidx.fragment.app.Fragment raw = getSupportFragmentManager().findFragmentById(R.id.map_container);
                if (!(raw instanceof MapsFragment)) return;
                MapsFragment f = (MapsFragment) raw;

                String speciesLabel = spinnerSpecies.getText() != null ? spinnerSpecies.getText().toString() : "";
                String speciesKey = "All Species".equalsIgnoreCase(speciesLabel) ? null : speciesLabelToKey.get(speciesLabel);

                String yearText = spinnerYear.getText() != null ? spinnerYear.getText().toString() : "";
                String year = yearText.startsWith("All") ? null : yearText.trim();

                String semText = spinnerSemester.getText() != null ? spinnerSemester.getText().toString() : "";
                String semester = semText.startsWith("All") ? null : semText.trim();

                boolean showHistoricalPins = switchHistorical == null || switchHistorical.isChecked();
                boolean showHeatmap = true;

                f.setMapFilters(speciesKey, year, semester, showHistoricalPins, showHeatmap);
            } catch (Exception e) {
                UiMessages.show(this, "Unable to apply map filters.");
            }
        };

        spinnerSpecies.setOnItemClickListener((p, v, pos, id) -> apply.run());
        spinnerYear.setOnItemClickListener((p, v, pos, id) -> apply.run());
        spinnerSemester.setOnItemClickListener((p, v, pos, id) -> apply.run());
        if (switchHistorical != null) switchHistorical.setOnCheckedChangeListener((buttonView, isChecked) -> apply.run());
    }

}
