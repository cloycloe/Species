package com.example.species;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AdminSpeciesActivity extends AppCompatActivity {
    private SessionManager sessionManager;
    private SpeciesCatalog catalog;

    private TextInputEditText etSearch;
    private LinearLayout container;
    private TextView tvEmpty;

    private List<String> allKeys = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_species);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        sessionManager = new SessionManager(this);
        if (!sessionManager.isSpeciesManager()) {
            finish();
            return;
        }

        AdminBottomNavHelper.setup(this, R.id.nav_admin_settings);

        catalog = new SpeciesCatalog(this);

        findViewById(R.id.btnBackAdminSpecies).setOnClickListener(v -> finish());
        etSearch = findViewById(R.id.etSpeciesSearch);
        container = findViewById(R.id.containerAdminSpecies);
        tvEmpty = findViewById(R.id.tvEmptyAdminSpecies);

        allKeys = catalog.sortedSpeciesKeys();
        bindList("");

        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    bindList(s == null ? "" : s.toString());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
    }

    private void bindList(String queryRaw) {
        if (container == null) return;
        container.removeAllViews();

        String q = queryRaw == null ? "" : queryRaw.trim().toLowerCase(Locale.getDefault());
        List<String> filtered = new ArrayList<>();
        for (String k : allKeys) {
            String display = catalog.getDisplayName(k);
            if (q.isEmpty()
                    || k.toLowerCase(Locale.getDefault()).contains(q)
                    || (display != null && display.toLowerCase(Locale.getDefault()).contains(q))) {
                filtered.add(k);
            }
        }

        if (filtered.isEmpty()) {
            if (tvEmpty != null) tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        if (tvEmpty != null) tvEmpty.setVisibility(View.GONE);

        for (String key : filtered) {
            container.addView(buildCard(key));
        }
    }

    private View buildCard(String key) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        card.setCardBackgroundColor(getColor(R.color.white));
        card.setRadius(dp(24));
        card.setCardElevation(0);
        card.setStrokeColor(getColor(R.color.stroke_soft));
        card.setStrokeWidth(dp(1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(16));

        TextView name = new TextView(this);
        name.setText(catalog.getDisplayName(key));
        name.setTextColor(getColor(R.color.text_primary));
        name.setTextSize(16);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);

        TextView sub = new TextView(this);
        sub.setText("Key: " + key);
        sub.setTextColor(getColor(R.color.text_secondary));
        sub.setTextSize(12);
        sub.setPadding(0, dp(6), 0, 0);

        com.google.android.material.button.MaterialButton btn =
                new com.google.android.material.button.MaterialButton(this, null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText("Edit text");
        btn.setTransformationMethod(null);
        btn.setCornerRadius(dp(18));
        btn.setStrokeColorResource(R.color.stroke_soft);
        btn.setTextColor(getColor(R.color.green_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(v -> openEditDialog(key));

        root.addView(name);
        root.addView(sub);
        root.addView(btn);
        card.addView(root);
        return card;
    }

    private void openEditDialog(String key) {
        View form = getLayoutInflater().inflate(R.layout.dialog_edit_species_text, null);
        TextView tvKey = form.findViewById(R.id.tvDlgKey);
        TextInputEditText etName = form.findViewById(R.id.etName);
        TextInputEditText etSci = form.findViewById(R.id.etScientific);
        TextInputEditText etDesc = form.findViewById(R.id.etDescription);
        TextInputEditText etHab = form.findViewById(R.id.etHabitat);
        TextInputEditText etChar = form.findViewById(R.id.etCharacteristics);

        if (tvKey != null) tvKey.setText("Key: " + key);

        JSONObject existing = SpeciesOverridesCache.getOverride(this, key);
        if (existing != null) {
            if (etName != null) etName.setText(existing.optString("name", ""));
            if (etSci != null) etSci.setText(existing.optString("scientific_name", ""));
            if (etDesc != null) etDesc.setText(existing.optString("description", ""));
            if (etHab != null) etHab.setText(existing.optString("habitat", ""));
            if (etChar != null) etChar.setText(existing.optString("characteristics", ""));
        } else {
            // Pre-fill name from bundled catalog for convenience.
            if (etName != null) etName.setText(catalog.getDisplayName(key));
        }

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.Theme_Species_RoundedDialog)
                .setView(form)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                try {
                    JSONObject o = new JSONObject();
                    putIfNotEmpty(o, "name", etName);
                    putIfNotEmpty(o, "scientific_name", etSci);
                    putIfNotEmpty(o, "description", etDesc);
                    putIfNotEmpty(o, "habitat", etHab);
                    putIfNotEmpty(o, "characteristics", etChar);

                    SpeciesOverridesRepository.upsert(this, key, o, new SpeciesOverridesRepository.Callback() {
                        @Override public void onSuccess() {
                            runOnUiThread(() -> {
                                Toast.makeText(AdminSpeciesActivity.this, "Saved.", Toast.LENGTH_SHORT).show();
                                dialog.dismiss();
                                bindList(etSearch != null ? etSearch.getText().toString() : "");
                            });
                        }

                        @Override public void onError(String message) {
                            runOnUiThread(() -> Toast.makeText(AdminSpeciesActivity.this, message, Toast.LENGTH_SHORT).show());
                        }
                    });
                } catch (Exception e) {
                    Toast.makeText(this, "Unable to save.", Toast.LENGTH_SHORT).show();
                }
            });
        });

        dialog.show();
    }

    private void putIfNotEmpty(JSONObject o, String key, TextInputEditText et) {
        if (et == null || et.getText() == null) return;
        String v = et.getText().toString().trim();
        if (!v.isEmpty()) {
            try { o.put(key, v); } catch (Exception ignored) {}
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}

