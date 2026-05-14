package com.example.species;

import android.app.Activity;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;

/**
 * Small reusable dialog for admins to edit a scan's species name/notes.
 * Intentionally does NOT allow changing the image in admin mode to keep
 * the workflow simple and avoid file permission issues.
 */
public final class AdminScanEditDialog {
    private final Activity activity;
    private final DatabaseHelper db;
    private final Runnable onSaved;

    public AdminScanEditDialog(Activity activity, DatabaseHelper db, Runnable onSaved) {
        this.activity = activity;
        this.db = db;
        this.onSaved = onSaved;
    }

    public void show(ScanItem scan) {
        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_edit_scan, null);

        ImageView ivCurrentImage = dialogView.findViewById(R.id.ivCurrentImage);
        MaterialButton btnChangeImage = dialogView.findViewById(R.id.btnChangeImage);
        TextInputEditText etSpeciesName = dialogView.findViewById(R.id.etSpeciesName);
        TextInputEditText etNotes = dialogView.findViewById(R.id.etNotes);

        // Disable changing image for admin tool (scan images are owned by the capturing device).
        if (btnChangeImage != null) {
            btnChangeImage.setVisibility(View.GONE);
        }

        // Load image as best-effort (file path or uri string).
        try {
            String imagePath = scan.getImagePath();
            if (imagePath != null && !imagePath.isEmpty()) {
                if (!imagePath.startsWith("content://") && !imagePath.startsWith("file://")) {
                    File f = new File(imagePath);
                    if (f.exists()) {
                        ivCurrentImage.setImageURI(Uri.fromFile(f));
                    }
                } else {
                    ivCurrentImage.setImageURI(Uri.parse(imagePath));
                }
            }
        } catch (Exception ignored) {
        }

        if (etSpeciesName != null) etSpeciesName.setText(scan.getSpeciesName());
        if (etNotes != null) etNotes.setText(scan.getNotes());

        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancel);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSave);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.Theme_Species_RoundedDialog)
                .setView(dialogView)
                .setCancelable(true)
                .create();

        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> dialog.dismiss());
        }
        if (btnSave != null) {
            btnSave.setOnClickListener(v -> {
                String speciesName = etSpeciesName != null ? etSpeciesName.getText().toString().trim() : "";
                String notes = etNotes != null ? etNotes.getText().toString().trim() : "";
                if (speciesName.isEmpty()) {
                    Toast.makeText(activity, "Species name cannot be empty", Toast.LENGTH_SHORT).show();
                    return;
                }
                db.updateScan(scan.getId(), scan.getImagePath(), speciesName, notes);
                Toast.makeText(activity, "Saved.", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                if (onSaved != null) onSaved.run();
            });
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }
}

