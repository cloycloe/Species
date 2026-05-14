package com.example.species;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Locale;

/**
 * Edit a capture that exists only in {@link DatabaseHelper}'s offline queue (not in Firestore yet).
 * Same form as {@link UserCaptureEditDialog} but persists to SQLite and keeps the original {@code docId}.
 */
public final class PendingCaptureEditDialog {
    private final Activity activity;
    private final Runnable onSaved;
    private static final String[] MODE_OPTIONS = {"Seen", "Heard"};

    public PendingCaptureEditDialog(Activity activity, Runnable onSaved) {
        this.activity = activity;
        this.onSaved = onSaved;
    }

    public void show(DatabaseHelper.PendingCaptureRow row) {
        if (row == null) return;

        View form = LayoutInflater.from(activity).inflate(R.layout.dialog_edit_capture_user, null);

        TextView tvTitle = form.findViewById(R.id.tvEditCaptureDialogTitle);
        TextView tvSubtitle = form.findViewById(R.id.tvEditCaptureDialogSubtitle);
        if (tvTitle != null) tvTitle.setText("Edit offline capture");
        if (tvSubtitle != null) {
            tvSubtitle.setText("Changes stay on this device until synced to your account.");
        }

        TextInputEditText etCommon = form.findViewById(R.id.etCommonName);
        TextInputEditText etSci = form.findViewById(R.id.etScientificName);
        TextInputEditText etDesc = form.findViewById(R.id.etDescription);
        TextInputEditText etLat = form.findViewById(R.id.etLatitude);
        TextInputEditText etLng = form.findViewById(R.id.etLongitude);
        TextInputEditText etNotes = form.findViewById(R.id.etNotes);
        TextInputEditText etObservedAt = form.findViewById(R.id.etObservedAt);
        TextInputEditText etTimeArrival = form.findViewById(R.id.etTimeOfArrival);
        MaterialAutoCompleteTextView etModeObs = form.findViewById(R.id.etModeOfObservation);
        TextInputEditText etStartTime = form.findViewById(R.id.etStartTime);
        TextInputEditText etEndTime = form.findViewById(R.id.etEndTime);

        final long[] millisHolder = new long[]{
                row.observedAt > 0 ? row.observedAt : row.createdAt
        };

        if (etCommon != null) etCommon.setText(nullToEmpty(row.commonName));
        if (etSci != null) etSci.setText(nullToEmpty(row.scientificName));
        if (etDesc != null) etDesc.setText(nullToEmpty(row.description));
        if (etNotes != null) etNotes.setText(nullToEmpty(row.notes));
        if (etLat != null && row.latitude != null) etLat.setText(String.valueOf(row.latitude));
        if (etLng != null && row.longitude != null) etLng.setText(String.valueOf(row.longitude));
        if (etTimeArrival != null) etTimeArrival.setText(nullToEmpty(row.timeOfArrival));
        if (etModeObs != null) {
            etModeObs.setAdapter(new ArrayAdapter<>(activity, R.layout.item_dropdown, MODE_OPTIONS));
            etModeObs.setKeyListener(null);
            String existingMode = nullToEmpty(row.modeOfObservation);
            if (existingMode.isEmpty()) existingMode = MODE_OPTIONS[0];
            etModeObs.setText(existingMode, false);
        }
        if (etStartTime != null) etStartTime.setText(nullToEmpty(row.startTime));
        if (etEndTime != null) etEndTime.setText(nullToEmpty(row.endTime));
        if (etObservedAt != null) {
            etObservedAt.setText(ObservationPicker.formatDateTime(Locale.getDefault(), millisHolder[0]));
            etObservedAt.setOnClickListener(v ->
                    ObservationPicker.show(activity, millisHolder[0], picked -> {
                        millisHolder[0] = picked;
                        etObservedAt.setText(ObservationPicker.formatDateTime(Locale.getDefault(), picked));
                    }));
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.Theme_Species_RoundedDialog)
                .setView(form)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String common = etCommon != null ? safe(etCommon.getText()) : "";
                    String sci = etSci != null ? safe(etSci.getText()) : "";
                    String desc = etDesc != null ? safe(etDesc.getText()) : "";
                    String notes = etNotes != null ? safe(etNotes.getText()) : "";

                    Double lat = parseDouble(etLat != null ? safe(etLat.getText()) : "");
                    Double lng = parseDouble(etLng != null ? safe(etLng.getText()) : "");

                    if (common.trim().isEmpty()) {
                        Toast.makeText(activity, "Common name is required.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    try {
                        new DatabaseHelper(activity).updatePendingCapture(
                                row.localId,
                                common,
                                sci,
                                desc,
                                lat,
                                lng,
                                notes,
                                millisHolder[0],
                                emptyToNull(etTimeArrival != null ? safe(etTimeArrival.getText()) : ""),
                                emptyToNull(etModeObs != null && etModeObs.getText() != null
                                        ? etModeObs.getText().toString() : ""),
                                emptyToNull(etStartTime != null ? safe(etStartTime.getText()) : ""),
                                emptyToNull(etEndTime != null ? safe(etEndTime.getText()) : "")
                        );
                    } catch (Exception e) {
                        Toast.makeText(activity, "Could not save changes.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    try {
                        OfflineCapturesRepository.syncBestEffort(activity.getApplicationContext());
                    } catch (Exception ignored) {
                    }

                    boolean online = NetworkAvailability.isOnline(activity);
                    Toast.makeText(activity,
                            online ? "Saved. Syncing now…" : "Saved offline. Will sync when online.",
                            Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    if (onSaved != null) onSaved.run();
                }));

        dialog.show();
    }

    private static String safe(android.text.Editable e) {
        return e == null ? "" : e.toString().trim();
    }

    private Double parseDouble(String s) {
        try {
            if (s == null || s.trim().isEmpty()) return null;
            return Double.parseDouble(s.trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String emptyToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
