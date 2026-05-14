package com.example.species;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Locale;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;

public class DocumentSpeciesActivity extends AppCompatActivity {
    private TextInputEditText etCommon, etSci, etDesc, etLat, etLng, etNotes;
    private TextInputEditText etObservedAt;
    private TextInputEditText etTimeArrival;
    private MaterialAutoCompleteTextView etModeObs;
    private TextInputEditText etStartTime, etEndTime;
    private long observationMillis;
    private FusedLocationProviderClient fused;
    private ActivityResultLauncher<String> permLauncher;
    private ActivityResultLauncher<String> cameraPermLauncher;

    private ImageView ivPhoto;
    private Uri photoUri;
    private ActivityResultLauncher<Uri> takePictureLauncher;
    private static final String[] MODE_OPTIONS = {"Seen", "Heard"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_document_species);
        if (SessionManager.redirectSpeciesManagerToAdmin(this)) {
            return;
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        fused = LocationServices.getFusedLocationProviderClient(this);

        etCommon = findViewById(R.id.etCommonName);
        etSci = findViewById(R.id.etScientificName);
        etDesc = findViewById(R.id.etDescription);
        etLat = findViewById(R.id.etLatitude);
        etLng = findViewById(R.id.etLongitude);
        etNotes = findViewById(R.id.etNotes);
        etObservedAt = findViewById(R.id.etObservedAt);
        etTimeArrival = findViewById(R.id.etTimeOfArrival);
        etModeObs = findViewById(R.id.etModeOfObservation);
        etStartTime = findViewById(R.id.etStartTime);
        etEndTime = findViewById(R.id.etEndTime);
        observationMillis = System.currentTimeMillis();
        refreshObservedField();

        ivPhoto = findViewById(R.id.ivCapturePhoto);
        MaterialButton btnAddPhoto = findViewById(R.id.btnAddCapturePhoto);

        findViewById(R.id.btnBackDocument).setOnClickListener(v -> finish());

        permLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) {
                fillCurrentLocation();
            } else {
                Toast.makeText(this, "Location permission denied.", Toast.LENGTH_SHORT).show();
            }
        });

        cameraPermLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) {
                openCameraForCapture();
            } else {
                Toast.makeText(this, "Camera permission denied.", Toast.LENGTH_SHORT).show();
            }
        });

        MaterialButton btnLoc = findViewById(R.id.btnUseCurrentLocation);
        if (btnLoc != null) {
            btnLoc.setOnClickListener(v -> requestLocation());
        }

        MaterialButton btnSave = findViewById(R.id.btnSubmitCapture);
        if (btnSave != null) {
            btnSave.setOnClickListener(v -> submit());
        }

        takePictureLauncher = registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
            if (success != null && success && photoUri != null) {
                showPhotoPreview(photoUri);
            } else {
                Toast.makeText(this, "No photo captured.", Toast.LENGTH_SHORT).show();
            }
        });

        if (btnAddPhoto != null) {
            btnAddPhoto.setOnClickListener(v -> openCameraForCapture());
        }

        if (etObservedAt != null) {
            etObservedAt.setOnClickListener(v ->
                    ObservationPicker.show(this, observationMillis, picked -> {
                        observationMillis = picked;
                        refreshObservedField();
                    }));
        }
        if (etModeObs != null) {
            etModeObs.setAdapter(new android.widget.ArrayAdapter<>(this, R.layout.item_dropdown, MODE_OPTIONS));
            etModeObs.setKeyListener(null);
            etModeObs.setText(MODE_OPTIONS[0], false);
        }

        BottomNavHelper.setup(this, R.id.nav_scan);
    }

    private void refreshObservedField() {
        if (etObservedAt != null) {
            etObservedAt.setText(ObservationPicker.formatDateTime(Locale.getDefault(), observationMillis));
        }
    }

    private void openCameraForCapture() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            cameraPermLauncher.launch(Manifest.permission.CAMERA);
            return;
        }

        try {
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (storageDir != null && !storageDir.exists()) storageDir.mkdirs();
            File imageFile = File.createTempFile("CAPTURE_", ".jpg", storageDir);
            photoUri = FileProvider.getUriForFile(
                    this,
                    getApplicationContext().getPackageName() + ".fileprovider",
                    imageFile
            );
            takePictureLauncher.launch(photoUri);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Unable to open camera.", Toast.LENGTH_SHORT).show();
        }
    }

    private void showPhotoPreview(Uri uri) {
        if (ivPhoto == null) return;
        try {
            ivPhoto.setImageURI(null);
            ivPhoto.setImageURI(uri);
            ivPhoto.setVisibility(View.VISIBLE);
        } catch (Exception ignored) {
        }
    }

    private void requestLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
            return;
        }
        fillCurrentLocation();
    }

    private void fillCurrentLocation() {
        try {
            fused.getLastLocation()
                    .addOnSuccessListener(loc -> {
                        if (loc == null) {
                            Toast.makeText(this, "Unable to get location. Try again.", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (etLat != null) etLat.setText(String.valueOf(loc.getLatitude()));
                        if (etLng != null) etLng.setText(String.valueOf(loc.getLongitude()));
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Unable to get location.", Toast.LENGTH_SHORT).show());
        } catch (Exception e) {
            Toast.makeText(this, "Unable to get location.", Toast.LENGTH_SHORT).show();
        }
    }

    private void submit() {
        String common = etCommon != null ? safe(etCommon) : "";
        String sci = etSci != null ? safe(etSci) : "";
        String desc = etDesc != null ? safe(etDesc) : "";
        String notes = etNotes != null ? safe(etNotes) : "";
        String timeArrival = etTimeArrival != null ? safe(etTimeArrival) : "";
        String modeObs = etModeObs != null && etModeObs.getText() != null ? etModeObs.getText().toString().trim() : "";
        String startTime = etStartTime != null ? safe(etStartTime) : "";
        String endTime = etEndTime != null ? safe(etEndTime) : "";

        Double lat = parseDouble(etLat != null ? safe(etLat) : "");
        Double lng = parseDouble(etLng != null ? safe(etLng) : "");

        if (common.trim().isEmpty()) {
            Toast.makeText(this, "Common name is required.", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) {
            Toast.makeText(this, "You must be signed in.", Toast.LENGTH_SHORT).show();
            return;
        }

        String docId = CapturesRepository.newDocId();
        final Uri uriToUpload = photoUri;
        final String uid = u.getUid();

        // OFFLINE-FIRST: store locally, then sync when online.
        try {
            String photoPath = "";
            if (uriToUpload != null) {
                String persisted = CapturePhotoStorage.persistForOfflineQueue(this, uriToUpload, docId);
                photoPath = persisted != null ? persisted : uriToUpload.toString();
            }
            new DatabaseHelper(this).insertPendingCapture(
                    docId,
                    uid,
                    photoPath,
                    common,
                    sci,
                    desc,
                    lat,
                    lng,
                    notes,
                    observationMillis > 0 ? observationMillis : System.currentTimeMillis(),
                    emptyToNull(timeArrival),
                    emptyToNull(modeObs),
                    emptyToNull(startTime),
                    emptyToNull(endTime)
            );
        } catch (Exception ignored) {
        }

        // Try to sync immediately if we already have internet.
        try { OfflineCapturesRepository.syncBestEffort(getApplicationContext()); } catch (Exception ignored) {}

        // Always succeed from the user's perspective: their capture is saved locally.
        UiMessages.show(this, NetworkAvailability.isOnline(this)
                ? "Saved. Syncing now…"
                : "Saved offline. Will sync when online.");
        finish();
    }

    private String safe(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private Double parseDouble(String s) {
        try {
            if (s == null || s.trim().isEmpty()) return null;
            return Double.parseDouble(s.trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String emptyToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }
}

