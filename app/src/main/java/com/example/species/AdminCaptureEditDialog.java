package com.example.species;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Locale;

public final class AdminCaptureEditDialog {
    private final Activity activity;
    private final Runnable onSaved;

    public AdminCaptureEditDialog(Activity activity, Runnable onSaved) {
        this.activity = activity;
        this.onSaved = onSaved;
    }

    public void show(CaptureItem item) {
        View form = LayoutInflater.from(activity).inflate(R.layout.dialog_edit_capture, null);

        TextInputEditText etCommon = form.findViewById(R.id.etCommonName);
        TextInputEditText etSci = form.findViewById(R.id.etScientificName);
        TextInputEditText etDesc = form.findViewById(R.id.etDescription);
        TextInputEditText etLat = form.findViewById(R.id.etLatitude);
        TextInputEditText etLng = form.findViewById(R.id.etLongitude);
        TextInputEditText etNotes = form.findViewById(R.id.etNotes);
        TextInputEditText etObservedAt = form.findViewById(R.id.etObservedAt);
        TextInputEditText etLocationName = form.findViewById(R.id.etLocationName);
        TextInputEditText etStation = form.findViewById(R.id.etStation);
        TextInputEditText etTimeArrival = form.findViewById(R.id.etTimeOfArrival);
        TextInputEditText etIndividuals = form.findViewById(R.id.etNumberOfIndividuals);
        TextInputEditText etModeObs = form.findViewById(R.id.etModeOfObservation);
        TextInputEditText etStartTime = form.findViewById(R.id.etStartTime);
        TextInputEditText etEndTime = form.findViewById(R.id.etEndTime);
        TextInputEditText etTransectLen = form.findViewById(R.id.etLengthOfTransect);
        TextInputEditText etWeather = form.findViewById(R.id.etWeatherCondition);
        TextInputEditText etElevation = form.findViewById(R.id.etElevationMasl);
        TextInputEditText etObserver = form.findViewById(R.id.etObserver);

        final long[] millisHolder = new long[]{
                ObservationPicker.displayMillis(item.getObservedAt(), item.getCreatedAt(), item.getUpdatedAt())
        };

        if (etCommon != null) etCommon.setText(item.getCommonName());
        if (etSci != null) etSci.setText(item.getScientificName());
        if (etDesc != null) etDesc.setText(item.getDescription());
        if (etNotes != null) etNotes.setText(item.getNotes());
        if (etLat != null && item.getLatitude() != null) etLat.setText(String.valueOf(item.getLatitude()));
        if (etLng != null && item.getLongitude() != null) etLng.setText(String.valueOf(item.getLongitude()));
        if (etLocationName != null) etLocationName.setText(nullToEmpty(item.getLocationName()));
        if (etStation != null) etStation.setText(nullToEmpty(item.getStation()));
        if (etTimeArrival != null) etTimeArrival.setText(nullToEmpty(item.getTimeOfArrival()));
        if (etIndividuals != null && item.getNumberOfIndividuals() != null) {
            etIndividuals.setText(String.valueOf(item.getNumberOfIndividuals()));
        }
        if (etModeObs != null) etModeObs.setText(nullToEmpty(item.getModeOfObservation()));
        if (etStartTime != null) etStartTime.setText(nullToEmpty(item.getStartTime()));
        if (etEndTime != null) etEndTime.setText(nullToEmpty(item.getEndTime()));
        if (etTransectLen != null) etTransectLen.setText(nullToEmpty(item.getLengthOfTransect()));
        if (etWeather != null) etWeather.setText(nullToEmpty(item.getWeatherCondition()));
        if (etElevation != null) etElevation.setText(nullToEmpty(item.getElevationMasl()));
        if (etObserver != null) etObserver.setText(nullToEmpty(item.getObserver()));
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
                    Integer individuals = parseInt(etIndividuals != null ? safe(etIndividuals.getText()) : "");

                    if (common.trim().isEmpty()) {
                        UiMessages.show(activity, "Common name is required.");
                        return;
                    }

                    CapturesRepository.adminUpdate(item.getId(), common, sci, desc, lat, lng, notes, millisHolder[0],
                            emptyToNull(etLocationName != null ? safe(etLocationName.getText()) : ""),
                            emptyToNull(etStation != null ? safe(etStation.getText()) : ""),
                            emptyToNull(etTimeArrival != null ? safe(etTimeArrival.getText()) : ""),
                            individuals,
                            emptyToNull(etModeObs != null ? safe(etModeObs.getText()) : ""),
                            emptyToNull(etStartTime != null ? safe(etStartTime.getText()) : ""),
                            emptyToNull(etEndTime != null ? safe(etEndTime.getText()) : ""),
                            emptyToNull(etTransectLen != null ? safe(etTransectLen.getText()) : ""),
                            emptyToNull(etWeather != null ? safe(etWeather.getText()) : ""),
                            emptyToNull(etElevation != null ? safe(etElevation.getText()) : ""),
                            emptyToNull(etObserver != null ? safe(etObserver.getText()) : ""),
                            new CapturesRepository.OpCallback() {
                                @Override public void onSuccess() {
                                    activity.runOnUiThread(() -> {
                                        UiMessages.show(activity, "Saved.");
                                        dialog.dismiss();
                                        if (onSaved != null) onSaved.run();
                                    });
                                }

                                @Override public void onError(String message) {
                                    activity.runOnUiThread(() ->
                                            UiMessages.show(activity, message));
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

    private Integer parseInt(String s) {
        try {
            if (s == null || s.trim().isEmpty()) return null;
            return Integer.parseInt(s.trim());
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
