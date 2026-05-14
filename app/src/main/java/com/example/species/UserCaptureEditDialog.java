package com.example.species;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Locale;

public final class UserCaptureEditDialog {
    private final Activity activity;
    private final Runnable onSaved;
    private static final String[] MODE_OPTIONS = {"Seen", "Heard"};

    public UserCaptureEditDialog(Activity activity, Runnable onSaved) {
        this.activity = activity;
        this.onSaved = onSaved;
    }

    public void show(CaptureItem item) {
        View form = LayoutInflater.from(activity).inflate(R.layout.dialog_edit_capture_user, null);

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
                ObservationPicker.displayMillis(item.getObservedAt(), item.getCreatedAt(), item.getUpdatedAt())
        };

        if (etCommon != null) etCommon.setText(item.getCommonName());
        if (etSci != null) etSci.setText(item.getScientificName());
        if (etDesc != null) etDesc.setText(item.getDescription());
        if (etNotes != null) etNotes.setText(item.getNotes());
        if (etLat != null && item.getLatitude() != null) etLat.setText(String.valueOf(item.getLatitude()));
        if (etLng != null && item.getLongitude() != null) etLng.setText(String.valueOf(item.getLongitude()));
        if (etTimeArrival != null) etTimeArrival.setText(nullToEmpty(item.getTimeOfArrival()));
        if (etModeObs != null) {
            etModeObs.setAdapter(new ArrayAdapter<>(activity, R.layout.item_dropdown, MODE_OPTIONS));
            etModeObs.setKeyListener(null);
            String existingMode = nullToEmpty(item.getModeOfObservation());
            if (existingMode.isEmpty()) existingMode = MODE_OPTIONS[0];
            etModeObs.setText(existingMode, false);
        }
        if (etStartTime != null) etStartTime.setText(nullToEmpty(item.getStartTime()));
        if (etEndTime != null) etEndTime.setText(nullToEmpty(item.getEndTime()));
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

                    CapturesRepository.upsert(activity, item.getId(), item.getPhotoUrl(), common, sci, desc, lat, lng, notes,
                            millisHolder[0],
                            null,
                            null,
                            emptyToNull(etTimeArrival != null ? safe(etTimeArrival.getText()) : ""),
                            null,
                            emptyToNull(etModeObs != null && etModeObs.getText() != null ? etModeObs.getText().toString() : ""),
                            emptyToNull(etStartTime != null ? safe(etStartTime.getText()) : ""),
                            emptyToNull(etEndTime != null ? safe(etEndTime.getText()) : ""),
                            null,
                            null,
                            null,
                            null,
                            new CapturesRepository.OpCallback() {
                                @Override public void onSuccess() {
                                    activity.runOnUiThread(() -> {
                                        Toast.makeText(activity, "Saved.", Toast.LENGTH_SHORT).show();
                                        dialog.dismiss();
                                        if (onSaved != null) onSaved.run();
                                    });
                                }

                                @Override public void onError(String message) {
                                    activity.runOnUiThread(() ->
                                            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show());
                                }
                            });
                }));

        dialog.show();
    }

    private String safe(android.text.Editable e) { return e == null ? "" : e.toString().trim(); }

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
