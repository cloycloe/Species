package com.example.species;

import androidx.appcompat.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Admin-only screen: list + add/edit/delete for BMS / PAMB historical records.
 * Writes go through {@link HistoricalRecordsRepository} which pushes to Firestore
 * and mirrors into SQLite.
 */
public class AdminHistoricalActivity extends AppCompatActivity {

    private static final String[] SEM_OPTIONS = {"1st Sem", "2nd Sem", "(none)"};
    private static final String[] MODE_OPTIONS = {"Seen", "Heard"};

    private SessionManager sessionManager;
    private SpeciesCatalog speciesCatalog;

    private TextView tvHistCount;
    private TextView tvHistCountLabel;
    private TextView tvHistSpeciesCount;
    private TextView tvHistSyncStatus;
    private TextView tvEmptyHistorical;
    private TextView tvHistListHint;
    private LinearLayout containerHistorical;
    private MaterialButton btnSyncHistorical;
    private View vSyncDot;
    private SwipeRefreshLayout swipeRefresh;

    private final List<String> dialogSpeciesKeys = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_historical);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        sessionManager = new SessionManager(this);
        speciesCatalog = new SpeciesCatalog(this);

        if (!sessionManager.isSpeciesManager()) {
            openDashboard();
            return;
        }

        AdminBottomNavHelper.setup(this, R.id.nav_admin_records);

        tvHistCount         = findViewById(R.id.tvHistCount);
        tvHistCountLabel    = findViewById(R.id.tvHistCountLabel);
        tvHistSpeciesCount  = findViewById(R.id.tvHistSpeciesCount);
        tvHistSyncStatus    = findViewById(R.id.tvHistSyncStatus);
        tvEmptyHistorical   = findViewById(R.id.tvEmptyHistorical);
        tvHistListHint      = findViewById(R.id.tvHistListHint);
        containerHistorical = findViewById(R.id.containerHistorical);
        btnSyncHistorical   = findViewById(R.id.btnSyncHistorical);
        vSyncDot            = findViewById(R.id.vSyncDot);
        swipeRefresh        = findViewById(R.id.swipeRefreshAdminHistorical);

        findViewById(R.id.btnBackHistorical).setOnClickListener(v -> finish());
        findViewById(R.id.btnAddHistorical).setOnClickListener(v -> showEditDialog(null));
        btnSyncHistorical.setOnClickListener(v -> doSync());

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(() -> {
                // Pull cloud updates, then refresh list.
                doSync();
            });
        }

        reloadList();
        doSync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sessionManager.isSpeciesManager()) {
            openDashboard();
            return;
        }
        reloadList();
    }

    // -------- Stats + list --------

    private void reloadList() {
        List<BmsHistoricalRecord> records = HistoricalRecordsRepository.getAll(this);

        tvHistCount.setText(String.valueOf(records.size()));
        if (tvHistCountLabel != null) tvHistCountLabel.setText("");

        Set<String> uniqueSpecies = new HashSet<>();
        for (BmsHistoricalRecord r : records) {
            if (r.getSpeciesKey() != null && !r.getSpeciesKey().isEmpty()) {
                uniqueSpecies.add(r.getSpeciesKey().trim().toLowerCase());
            }
        }
        tvHistSpeciesCount.setText(String.valueOf(uniqueSpecies.size()));
        tvHistListHint.setText(records.isEmpty() ? "" : records.size() + " total");

        containerHistorical.removeAllViews();
        if (records.isEmpty()) {
            tvEmptyHistorical.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyHistorical.setVisibility(View.GONE);
        for (BmsHistoricalRecord r : records) {
            containerHistorical.addView(buildRecordCard(r));
        }
    }

    private MaterialCardView buildRecordCard(BmsHistoricalRecord r) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);
        card.setCardBackgroundColor(getColor(R.color.white));
        card.setRadius(dp(20));
        card.setCardElevation(0);
        card.setStrokeColor(getColor(R.color.stroke_soft));
        card.setStrokeWidth(dp(1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Species chip + year pill row
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView speciesChip = new TextView(this);
        speciesChip.setText(speciesCatalog.getDisplayName(r.getSpeciesKey()));
        speciesChip.setTextColor(getColor(R.color.green_primary));
        speciesChip.setTextSize(12);
        speciesChip.setTypeface(speciesChip.getTypeface(), Typeface.BOLD);
        speciesChip.setBackgroundResource(R.drawable.bg_record_chip);
        speciesChip.setPadding(dp(10), dp(5), dp(10), dp(5));
        chipRow.addView(speciesChip);

        if (!TextUtils.isEmpty(r.getYear())) {
            chipRow.addView(spacer(8));
            TextView yearPill = new TextView(this);
            String yText = r.getYear();
            if (!TextUtils.isEmpty(r.getSemester())) yText += " \u00B7 " + r.getSemester();
            yearPill.setText(yText);
            yearPill.setTextColor(getColor(R.color.text_secondary));
            yearPill.setTextSize(12);
            yearPill.setPadding(dp(10), dp(5), dp(10), dp(5));
            chipRow.addView(yearPill);
        }
        content.addView(chipRow);

        // Primary title row = Site, Barangay
        TextView siteLine = new TextView(this);
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(r.getSite())) sb.append(r.getSite());
        if (!TextUtils.isEmpty(r.getBarangay())) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(r.getBarangay());
        }
        if (sb.length() == 0) sb.append("Unnamed site");
        siteLine.setText(sb.toString());
        siteLine.setTextColor(getColor(R.color.text_primary));
        siteLine.setTextSize(16);
        siteLine.setTypeface(siteLine.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams siteLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        siteLp.topMargin = dp(10);
        siteLine.setLayoutParams(siteLp);
        content.addView(siteLine);

        // Key-value rows (only if there's data)
        if (r.getCount() != null) {
            content.addView(kvRow("Count", String.valueOf(r.getCount())));
        }
        if (!TextUtils.isEmpty(r.getStation())) {
            content.addView(kvRow("Station", r.getStation()));
        }
        if (!TextUtils.isEmpty(r.getTimeOfArrival())) {
            content.addView(kvRow("Time of arrival", r.getTimeOfArrival()));
        }
        if (!TextUtils.isEmpty(r.getModeOfObservation())) {
            content.addView(kvRow("Mode of observation", r.getModeOfObservation()));
        }
        if (!TextUtils.isEmpty(r.getElevationMasl())) {
            content.addView(kvRow("Elevation", r.getElevationMasl() + " masl"));
        }
        content.addView(kvRow("Coords",
                String.format(Locale.US, "%.5f, %.5f", r.getLatitude(), r.getLongitude())));
        if (!TextUtils.isEmpty(r.getNotes())) {
            content.addView(kvRow("Notes", r.getNotes()));
        }

        TextView idLine = new TextView(this);
        idLine.setText("ID: " + r.getRecordId());
        idLine.setTextColor(getColor(R.color.text_secondary));
        idLine.setTextSize(10);
        LinearLayout.LayoutParams idLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        idLp.topMargin = dp(10);
        idLine.setLayoutParams(idLp);
        content.addView(idLine);

        // Action row
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(12);
        actionRow.setLayoutParams(actionParams);

        MaterialButton editBtn = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        editBtn.setText("Edit");
        editBtn.setTransformationMethod(null);
        editBtn.setCornerRadius(dp(14));
        editBtn.setStrokeColorResource(R.color.stroke_soft);
        editBtn.setTextColor(getColor(R.color.green_primary));
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        editParams.setMarginEnd(dp(8));
        editBtn.setLayoutParams(editParams);
        editBtn.setOnClickListener(v -> showEditDialog(r));

        MaterialButton deleteBtn = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        deleteBtn.setText("Delete");
        deleteBtn.setTransformationMethod(null);
        deleteBtn.setCornerRadius(dp(14));
        deleteBtn.setStrokeColorResource(R.color.stroke_soft);
        deleteBtn.setTextColor(Color.parseColor("#D9534F"));
        LinearLayout.LayoutParams delParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        deleteBtn.setLayoutParams(delParams);
        deleteBtn.setOnClickListener(v -> confirmDelete(r));

        actionRow.addView(editBtn);
        actionRow.addView(deleteBtn);
        content.addView(actionRow);

        card.addView(content);
        return card;
    }

    private LinearLayout kvRow(String key, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        row.setLayoutParams(lp);

        TextView k = new TextView(this);
        k.setText(key);
        k.setTextColor(getColor(R.color.text_secondary));
        k.setTextSize(12);
        k.setWidth(dp(80));
        row.addView(k);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(getColor(R.color.text_primary));
        v.setTextSize(13);
        row.addView(v);
        return row;
    }

    private View spacer(int widthDp) {
        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), 1));
        return sp;
    }

    // -------- Sync --------

    private void doSync() {
        if (!NetworkAvailability.isOnline(this)) {
            setSyncState(SyncState.OFFLINE, "Offline. Showing locally cached records.");
            if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
            return;
        }
        setSyncState(SyncState.SYNCING, "Syncing from cloud...");
        btnSyncHistorical.setEnabled(false);
        HistoricalRecordsRepository.syncFromCloud(this, new HistoricalRecordsRepository.SyncCallback() {
            @Override public void onSuccess(int recordsSynced) {
                btnSyncHistorical.setEnabled(true);
                String when = new SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(new Date());
                setSyncState(SyncState.OK, "Synced " + recordsSynced + " record"
                        + (recordsSynced == 1 ? "" : "s") + " \u00B7 " + when);
                reloadList();
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
            }
            @Override public void onError(String message) {
                btnSyncHistorical.setEnabled(true);
                setSyncState(SyncState.ERROR, message);
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
            }
        });
    }

    private enum SyncState { OK, SYNCING, OFFLINE, ERROR }

    private void setSyncState(SyncState state, String msg) {
        tvHistSyncStatus.setText(msg);
        int dot;
        switch (state) {
            case OK:       dot = R.drawable.bg_sync_dot_green; break;
            case SYNCING:  dot = R.drawable.bg_sync_dot_amber; break;
            case OFFLINE:  dot = R.drawable.bg_sync_dot_amber; break;
            case ERROR:
            default:       dot = R.drawable.bg_sync_dot_red;   break;
        }
        vSyncDot.setBackgroundResource(dot);
    }

    // -------- Add/Edit dialog --------

    private void showEditDialog(@Nullable BmsHistoricalRecord existing) {
        View form = LayoutInflater.from(this).inflate(R.layout.dialog_edit_historical, null, false);

        TextView dlgTitle = form.findViewById(R.id.dlgTitle);
        TextView dlgSubtitle = form.findViewById(R.id.dlgSubtitle);
        TextInputEditText etSpecies = form.findViewById(R.id.dlgEtSpecies);
        MaterialAutoCompleteTextView spinnerSemester = form.findViewById(R.id.dlgSpinnerSemester);
        TextInputEditText etYear       = form.findViewById(R.id.dlgEtYear);
        TextInputEditText etLat        = form.findViewById(R.id.dlgEtLat);
        TextInputEditText etLng        = form.findViewById(R.id.dlgEtLng);
        TextInputEditText etCount      = form.findViewById(R.id.dlgEtCount);
        TextInputEditText etSite       = form.findViewById(R.id.dlgEtSite);
        TextInputEditText etBarangay   = form.findViewById(R.id.dlgEtBarangay);
        TextInputEditText etStation    = form.findViewById(R.id.dlgEtStation);
        TextInputEditText etElevation  = form.findViewById(R.id.dlgEtElevation);
        TextInputEditText etTimeArrival = form.findViewById(R.id.dlgEtTimeOfArrival);
        MaterialAutoCompleteTextView etModeObs    = form.findViewById(R.id.dlgEtModeOfObservation);
        TextInputEditText etNotes      = form.findViewById(R.id.dlgEtNotes);

        dlgTitle.setText(existing == null ? "Add historical record" : "Edit historical record");
        dlgSubtitle.setText(existing == null
                ? "Field survey observation details"
                : "Update values and save to sync to all users");

        // Keep a list of valid keys so free-text entry can still be validated.
        dialogSpeciesKeys.clear();
        for (String key : speciesCatalog.sortedSpeciesKeys()) {
            dialogSpeciesKeys.add(key);
        }

        ArrayAdapter<String> semAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_list_item_1, SEM_OPTIONS);
        spinnerSemester.setAdapter(semAdapter);
        spinnerSemester.setKeyListener(null);

        if (etModeObs != null) {
            ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_list_item_1, MODE_OPTIONS);
            etModeObs.setAdapter(modeAdapter);
            etModeObs.setKeyListener(null);
        }

        final int[] selectedSemester = { -1 };
        spinnerSemester.setOnItemClickListener((parent, v, pos, id) -> selectedSemester[0] = pos);

        if (existing != null) {
            if (etSpecies != null) {
                String existingKey = safe(existing.getSpeciesKey());
                String display = speciesCatalog.getDisplayName(existingKey);
                etSpecies.setText((display != null && !display.trim().isEmpty()) ? display : existingKey);
            }
            int semIdx;
            if ("1st Sem".equalsIgnoreCase(existing.getSemester())) semIdx = 0;
            else if ("2nd Sem".equalsIgnoreCase(existing.getSemester())) semIdx = 1;
            else semIdx = 2;
            spinnerSemester.setText(SEM_OPTIONS[semIdx], false);
            selectedSemester[0] = semIdx;

            etYear.setText(safe(existing.getYear()));
            etLat.setText(String.valueOf(existing.getLatitude()));
            etLng.setText(String.valueOf(existing.getLongitude()));
            if (existing.getCount() != null) etCount.setText(String.valueOf(existing.getCount()));
            etSite.setText(safe(existing.getSite()));
            etBarangay.setText(safe(existing.getBarangay()));
            etStation.setText(safe(existing.getStation()));
            etElevation.setText(safe(existing.getElevationMasl()));
            if (etTimeArrival != null) etTimeArrival.setText(safe(existing.getTimeOfArrival()));
            if (etModeObs != null) {
                String existingMode = safe(existing.getModeOfObservation());
                if (existingMode.isEmpty()) existingMode = MODE_OPTIONS[0];
                etModeObs.setText(existingMode, false);
            }
            etNotes.setText(safe(existing.getNotes()));
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.Theme_Species_RoundedDialog)
                .setView(form)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String speciesRaw = etSpecies != null ? textOf(etSpecies) : "";
            if (speciesRaw.isEmpty()) {
                Toast.makeText(this, "Species is required.", Toast.LENGTH_SHORT).show();
                return;
            }
            // Accept either a known display name (e.g., "Ferns") or a key (e.g., "ferns").
            String speciesKey = null;
            try {
                speciesKey = speciesCatalog.resolveKeyFromScanLabel(speciesRaw);
            } catch (Exception ignored) {
                speciesKey = null;
            }
            if (speciesKey == null || speciesKey.trim().isEmpty()) {
                String normalized = speciesRaw.trim().toLowerCase();
                if (dialogSpeciesKeys.contains(normalized)) {
                    speciesKey = normalized;
                }
            }
            if (speciesKey == null || speciesKey.trim().isEmpty()) {
                Toast.makeText(this, "Unknown species. Use a known label (e.g., Ants, Ferns, Orchids).", Toast.LENGTH_SHORT).show();
                return;
            }

            String latStr = textOf(etLat);
            String lngStr = textOf(etLng);
            if (latStr.isEmpty() || lngStr.isEmpty()) {
                Toast.makeText(this, "Latitude and longitude are required.", Toast.LENGTH_SHORT).show();
                return;
            }
            double lat, lng;
            try {
                lat = Double.parseDouble(latStr);
                lng = Double.parseDouble(lngStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Latitude/longitude must be numbers.", Toast.LENGTH_SHORT).show();
                return;
            }

            String year = textOf(etYear);
            if (!year.isEmpty()) {
                try {
                    int y = Integer.parseInt(year);
                    if (y < 1900 || y > 2100) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "Year looks invalid.", Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            Integer count = null;
            String countStr = textOf(etCount);
            if (!countStr.isEmpty()) {
                try { count = Integer.parseInt(countStr); }
                catch (NumberFormatException e) {
                    Toast.makeText(this, "Count must be a number.", Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            String semester = null;
            int semPos = selectedSemester[0];
            if (semPos == 0) semester = "1st Sem";
            else if (semPos == 1) semester = "2nd Sem";

            String existingId = existing != null ? existing.getRecordId() : "";
            BmsHistoricalRecord updated = new BmsHistoricalRecord(
                    existingId,
                    speciesKey,
                    lat,
                    lng,
                    year.isEmpty() ? null : year,
                    semester,
                    textOr(etStation),
                    etTimeArrival != null ? textOr(etTimeArrival) : null,
                    etModeObs != null ? textOr(etModeObs) : null,
                    count,
                    textOr(etSite),
                    textOr(etBarangay),
                    textOr(etElevation),
                    textOr(etNotes),
                    existing != null ? existing.getSourceLabel() : "Admin (HamiTrekScan)"
            );

            saveRecord(updated, dialog);
        }));
        dialog.show();
    }

    private void saveRecord(BmsHistoricalRecord record, AlertDialog dialog) {
        Toast.makeText(this, "Saving...", Toast.LENGTH_SHORT).show();
        HistoricalRecordsRepository.save(this, record, new HistoricalRecordsRepository.WriteCallback() {
            @Override public void onSuccess() {
                Toast.makeText(AdminHistoricalActivity.this,
                        "Saved. Other users will see this on their next sync.",
                        Toast.LENGTH_LONG).show();
                dialog.dismiss();
                reloadList();
            }
            @Override public void onError(String message) {
                // Local save already succeeded inside the repository; close the
                // dialog and refresh, then surface the cloud-sync warning
                // as a non-blocking snackbar-style toast.
                dialog.dismiss();
                reloadList();
                Toast.makeText(AdminHistoricalActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmDelete(BmsHistoricalRecord r) {
        new AlertDialog.Builder(this)
                .setTitle("Delete record?")
                .setMessage("This will remove the record for everyone.")
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .setPositiveButton("Delete", (d, w) -> HistoricalRecordsRepository.delete(this, r.getRecordId(),
                        new HistoricalRecordsRepository.WriteCallback() {
                            @Override public void onSuccess() {
                                Toast.makeText(AdminHistoricalActivity.this,
                                        "Record deleted.", Toast.LENGTH_SHORT).show();
                                reloadList();
                            }
                            @Override public void onError(String message) {
                                // Local delete already succeeded; reload and
                                // just warn about the cloud side.
                                reloadList();
                                Toast.makeText(AdminHistoricalActivity.this,
                                        message, Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    /** Shows a readable dialog instead of a tiny toast for long PERMISSION_DENIED-style errors. */
    private void showErrorDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", (d, w) -> d.dismiss())
                .show();
    }

    // -------- utilities --------

    private static String safe(@Nullable String s) { return s == null ? "" : s; }

    private static String textOf(@Nullable TextView tv) {
        if (tv == null) return "";
        return tv.getText() == null ? "" : tv.getText().toString().trim();
    }

    @Nullable
    private static String textOr(@Nullable TextView tv) {
        String s = textOf(tv);
        return s.isEmpty() ? null : s;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void openDashboard() {
        Intent intent = new Intent(this, dashboard.class);
        startActivity(intent);
        finish();
    }
}
