package com.example.species;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ImagePreview extends AppCompatActivity {

    /** Minimum confidence (0-100) required to consider a classification reliable.
     * Below this, the result card shows a warning and Save asks for confirmation. */
    private static final float CONFIDENCE_THRESHOLD = 60f;

    private ImageView ivPreview;
    private MaterialButton btnRetake;
    private MaterialButton btnScan;
    private MaterialCardView resultCard;
    private TextView tvLocationStatus;
    private TextView tvDetectedSpecies;
    private TextView tvConfidence;
    private TextView tvUncertainHint;
    private TextView tvDescription;
    private TextView tvScientificName;
    private TextView tvHabitat;
    private TextView tvCharacteristics;
    private View sectionScientificName;
    private View sectionHabitat;
    private View sectionCharacteristics;
    private Uri imageUri;
    private boolean isFromCamera;
    private Double latitude;
    private Double longitude;
    private Bitmap currentBitmap;
    private SpeciesClassifier classifier;
    private SpeciesClassifier.DetectionResult detectionResult;
    private ExecutorService executorService;
    private FusedLocationProviderClient fusedLocationClient;
    private String overrideCommonName = "";
    private String overrideScientificName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_image_preview);
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Initialize views
        ivPreview = findViewById(R.id.ivPreview);
        btnRetake = findViewById(R.id.btnRetake);
        btnScan = findViewById(R.id.btnScan);
        resultCard = findViewById(R.id.resultCard);
        tvLocationStatus = findViewById(R.id.tvLocationStatus);
        tvDetectedSpecies = findViewById(R.id.tvDetectedSpecies);
        tvConfidence = findViewById(R.id.tvConfidence);
        tvUncertainHint = findViewById(R.id.tvUncertainHint);
        tvDescription = findViewById(R.id.tvDescription);
        tvScientificName = findViewById(R.id.tvScientificName);
        tvHabitat = findViewById(R.id.tvHabitat);
        tvCharacteristics = findViewById(R.id.tvCharacteristics);
        sectionScientificName = findViewById(R.id.sectionScientificName);
        sectionHabitat = findViewById(R.id.sectionHabitat);
        sectionCharacteristics = findViewById(R.id.sectionCharacteristics);

        if (tvDetectedSpecies != null) {
            tvDetectedSpecies.setOnClickListener(v -> openEditDetectedNamesDialog());
        }
        if (tvScientificName != null) {
            tvScientificName.setOnClickListener(v -> openEditDetectedNamesDialog());
        }
        
        // Initialize classifier
        executorService = Executors.newSingleThreadExecutor();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        try {
            classifier = new SpeciesClassifier(this);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to load classification model", Toast.LENGTH_SHORT).show();
        }
        
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finishWithSharedAxis());

        // Get image URI from intent
        imageUri = getIntent().getParcelableExtra("imageUri");
        isFromCamera = getIntent().getBooleanExtra("isFromCamera", false);
        
        // Get location if available (from camera capture)
        if (getIntent().hasExtra("latitude") && getIntent().hasExtra("longitude")) {
            latitude = getIntent().getDoubleExtra("latitude", 0.0);
            longitude = getIntent().getDoubleExtra("longitude", 0.0);
        }
        updateLocationStatus();

        if (imageUri != null) {
            displayImage(imageUri);
            // Use detection result from ScanNow if passed via intent
            if (getIntent().hasExtra("detectedClassName")) {
                detectionResult = detectionResultFromIntent();
                if (detectionResult != null) {
                    showDetectionResult(detectionResult);
                }
            } else {
                detectSpecies();
            }
        } else {
            Toast.makeText(this, "No image found", Toast.LENGTH_SHORT).show();
            finishWithSharedAxis();
        }

        // Button listeners
        btnRetake.setOnClickListener(v -> {
            // Go back to ScanNow activity
            finishWithSharedAxis();
        });

        btnScan.setOnClickListener(v -> confirmAndSave());
    }

    /** Build DetectionResult from intent extras (passed from ScanNow after classification). */
    private SpeciesClassifier.DetectionResult detectionResultFromIntent() {
        String className = getIntent().getStringExtra("detectedClassName");
        String description = getIntent().getStringExtra("detectedDescription");
        if (className == null) return null;
        if (description == null) description = "";
        float confidence = getIntent().getFloatExtra("confidencePercent", -1f);
        Float confidencePercent = confidence >= 0 ? confidence : null;
        JSONObject details = null;
        try {
            details = new JSONObject();
            details.put("description", description);
            String sn = getIntent().getStringExtra("detectedScientificName");
            if (sn != null) details.put("scientific_name", sn);
            String hab = getIntent().getStringExtra("detectedHabitat");
            if (hab != null) details.put("habitat", hab);
            String ch = getIntent().getStringExtra("detectedCharacteristics");
            if (ch != null) details.put("characteristics", ch);
        } catch (Exception ignored) {}
        return new SpeciesClassifier.DetectionResult(className, description, details, confidencePercent);
    }

    private void displayImage(Uri uri) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            currentBitmap = BitmapFactory.decodeStream(inputStream);
            if (currentBitmap != null) {
                currentBitmap = applyExifRotationIfNeeded(uri, currentBitmap);
                ivPreview.setImageBitmap(currentBitmap);
            } else {
                Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
            }
            if (inputStream != null) {
                inputStream.close();
            }
        } catch (FileNotFoundException e) {
            e.printStackTrace();
            Toast.makeText(this, "Image not found", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Error loading image", Toast.LENGTH_SHORT).show();
        }
    }

    private Bitmap applyExifRotationIfNeeded(Uri uri, Bitmap bitmap) {
        try {
            InputStream exifStream = getContentResolver().openInputStream(uri);
            if (exifStream == null) {
                return bitmap;
            }

            ExifInterface exifInterface = new ExifInterface(exifStream);
            int orientation = exifInterface.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            exifStream.close();

            Matrix matrix = new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(90);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(180);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(270);
                    break;
                default:
                    return bitmap;
            }

            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        } catch (Exception e) {
            return bitmap;
        }
    }
    
    private void detectSpecies() {
        if (classifier == null || currentBitmap == null) {
            return;
        }
        
        executorService.execute(() -> {
            try {
                // Run classification
                detectionResult = classifier.classify(currentBitmap);
                
                // Update UI on main thread
                new Handler(Looper.getMainLooper()).post(() -> {
                    showDetectionResult(detectionResult);
                });
            } catch (Exception e) {
                e.printStackTrace();
                new Handler(Looper.getMainLooper()).post(() -> {
                    Toast.makeText(this, "Detection failed", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }
    
    private void showDetectionResult(SpeciesClassifier.DetectionResult result) {
        if (result == null) {
            return;
        }

        String speciesName = formatSpeciesName(result.getClassName());
        if (overrideCommonName != null && !overrideCommonName.trim().isEmpty()) {
            speciesName = overrideCommonName.trim();
        }
        String accuracyText = result.getConfidencePercent() != null
                ? String.format(java.util.Locale.getDefault(), " (%.1f%% accuracy)", result.getConfidencePercent())
                : "";
        boolean isUndefinedImage = "Undefined Image".equalsIgnoreCase(result.getClassName());
        boolean isLowConfidence = result.getConfidencePercent() != null
                && result.getConfidencePercent() < CONFIDENCE_THRESHOLD;

        tvDetectedSpecies.setText(speciesName);
        if (result.getConfidencePercent() != null) {
            tvConfidence.setText(String.format(java.util.Locale.getDefault(),
                    "Accuracy: %.1f%%", result.getConfidencePercent()));
        } else {
            tvConfidence.setText("Accuracy unavailable");
        }
        tvDescription.setText(getDisplayText(result.getDescription(), "No description available."));
        String sci = overrideScientificName != null && !overrideScientificName.trim().isEmpty()
                ? overrideScientificName.trim()
                : result.getScientificName();
        bindOptionalSection(sectionScientificName, tvScientificName, sci);
        bindOptionalSection(sectionHabitat, tvHabitat, result.getHabitat());
        bindOptionalSection(sectionCharacteristics, tvCharacteristics, result.getCharacteristics());
        applyResultCardState(isUndefinedImage || isLowConfidence);

        if (tvUncertainHint != null) {
            tvUncertainHint.setVisibility(isLowConfidence && !isUndefinedImage
                    ? View.VISIBLE : View.GONE);
        }

        UiMessages.show(this, "Detected: " + speciesName + accuracyText);
    }

    private void openEditDetectedNamesDialog() {
        String currentCommon = tvDetectedSpecies != null ? String.valueOf(tvDetectedSpecies.getText()) : "";
        String currentSci = tvScientificName != null ? String.valueOf(tvScientificName.getText()) : "";
        if (overrideCommonName != null && !overrideCommonName.trim().isEmpty()) currentCommon = overrideCommonName.trim();
        if (overrideScientificName != null && !overrideScientificName.trim().isEmpty()) currentSci = overrideScientificName.trim();

        TextInputLayout tilCommon = new TextInputLayout(this);
        tilCommon.setHint("Specific name (what you want to save)");
        TextInputEditText etCommon = new TextInputEditText(this);
        etCommon.setText(currentCommon);
        tilCommon.addView(etCommon);

        TextInputLayout tilSci = new TextInputLayout(this);
        tilSci.setHint("Scientific name (optional)");
        TextInputEditText etSci = new TextInputEditText(this);
        etSci.setText(currentSci);
        tilSci.addView(etSci);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.addView(tilCommon);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
        tilSci.setLayoutParams(lp);
        root.addView(tilSci);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Edit detected name")
                .setView(root)
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .setPositiveButton("Save", (d, w) -> {
                    overrideCommonName = etCommon.getText() != null ? etCommon.getText().toString().trim() : "";
                    overrideScientificName = etSci.getText() != null ? etSci.getText().toString().trim() : "";
                    if (detectionResult != null) showDetectionResult(detectionResult);
                })
                .show();
    }
    
    private String formatSpeciesName(String className) {
        if (className == null || className.isEmpty()) {
            return "Unknown Species";
        }
        
        // Capitalize first letter of each word
        String[] words = className.split(" ");
        StringBuilder formatted = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) formatted.append(" ");
            if (!words[i].isEmpty()) {
                formatted.append(words[i].substring(0, 1).toUpperCase());
                if (words[i].length() > 1) {
                    formatted.append(words[i].substring(1));
                }
            }
        }
        return formatted.toString();
    }

    private void bindOptionalSection(View section, TextView valueView, String value) {
        if (value == null || value.trim().isEmpty()) {
            section.setVisibility(View.GONE);
            return;
        }
        section.setVisibility(View.VISIBLE);
        valueView.setText(value.trim());
    }

    private String getDisplayText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    private void applyResultCardState(boolean isWarning) {
        int backgroundColor = ContextCompat.getColor(this,
                isWarning ? R.color.warning_surface : R.color.surface_card);
        int strokeColor = ContextCompat.getColor(this,
                isWarning ? R.color.warning_stroke : R.color.stroke_soft);
        int accentColor = ContextCompat.getColor(this,
                isWarning ? R.color.warning_text : R.color.green_primary);

        resultCard.setCardBackgroundColor(backgroundColor);
        resultCard.setStrokeColor(strokeColor);
        tvConfidence.setTextColor(accentColor);
    }

    /**
     * If confidence is below the threshold, ask the user to confirm before
     * saving so bad matches don't silently pollute the history/map.
     */
    private void confirmAndSave() {
        boolean isUndefined = detectionResult != null
                && "Undefined Image".equalsIgnoreCase(detectionResult.getClassName());
        boolean isLowConfidence = detectionResult != null
                && detectionResult.getConfidencePercent() != null
                && detectionResult.getConfidencePercent() < CONFIDENCE_THRESHOLD;

        if (!isUndefined && !isLowConfidence) {
            saveToDatabase();
            return;
        }

        String confidenceNote = detectionResult != null
                && detectionResult.getConfidencePercent() != null
                ? String.format(java.util.Locale.getDefault(),
                        "The model is only %.1f%% confident about this match.",
                        detectionResult.getConfidencePercent())
                : "The model could not reliably identify this image.";

        new MaterialAlertDialogBuilder(this)
                .setTitle("Save uncertain match?")
                .setMessage(confidenceNote
                        + "\n\nFor the best data quality, try retaking the photo with better lighting "
                        + "and a closer framing of the subject. You can still save it if you're sure.")
                .setPositiveButton("Save anyway", (d, w) -> saveToDatabase())
                .setNeutralButton("Retake", (d, w) -> finish())
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .show();
    }

    private void saveToDatabase() {
        if (imageUri == null) {
            return;
        }

        if (isFromCamera && (latitude == null || longitude == null)) {
            saveCameraScanWithLocationFallback();
            return;
        }

        persistScan(latitude, longitude);
    }

    private void saveCameraScanWithLocationFallback() {
        if (!hasLocationPermission()) {
            updateLocationStatus("Location unavailable. This scan may not appear on the map.", false);
            persistScan(null, null);
            return;
        }

        try {
            fusedLocationClient.getLastLocation()
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            latitude = location.getLatitude();
                            longitude = location.getLongitude();
                            updateLocationStatus();
                            persistScan(latitude, longitude);
                        } else {
                            updateLocationStatus("Getting location for map...", true);
                            requestCurrentLocationAndSave();
                        }
                    })
                    .addOnFailureListener(e -> requestCurrentLocationAndSave());
        } catch (SecurityException se) {
            updateLocationStatus("Location unavailable. This scan may not appear on the map.", false);
            persistScan(null, null);
        }
    }

    private void requestCurrentLocationAndSave() {
        if (!hasLocationPermission()) {
            updateLocationStatus("Location unavailable. This scan may not appear on the map.", false);
            persistScan(null, null);
            return;
        }

        try {
            CancellationTokenSource cancellationTokenSource = new CancellationTokenSource();
            fusedLocationClient.getCurrentLocation(
                            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                            cancellationTokenSource.getToken()
                    )
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            latitude = location.getLatitude();
                            longitude = location.getLongitude();
                            updateLocationStatus();
                            persistScan(latitude, longitude);
                        } else {
                            updateLocationStatus("Location unavailable. This scan may not appear on the map.", false);
                            persistScan(null, null);
                        }
                    })
                    .addOnFailureListener(e -> {
                        updateLocationStatus("Location unavailable. This scan may not appear on the map.", false);
                        persistScan(null, null);
                    });
        } catch (SecurityException se) {
            updateLocationStatus("Location unavailable. This scan may not appear on the map.", false);
            persistScan(null, null);
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void updateLocationStatus() {
        if (!isFromCamera) {
            tvLocationStatus.setVisibility(View.GONE);
            return;
        }

        if (latitude != null && longitude != null) {
            updateLocationStatus("Location ready. This scan can appear on the map.", true);
        } else if (hasLocationPermission()) {
            updateLocationStatus("Location pending. Save will try to attach it for the map.", true);
        } else {
            updateLocationStatus("Location permission missing. This scan may not appear on the map.", false);
        }
    }

    private void updateLocationStatus(String message, boolean positiveState) {
        tvLocationStatus.setVisibility(View.VISIBLE);
        tvLocationStatus.setText(message);
        tvLocationStatus.setBackgroundResource(
                positiveState ? R.drawable.bg_history_action_edit : R.drawable.bg_history_action_delete
        );
        tvLocationStatus.setTextColor(ContextCompat.getColor(
                this,
                positiveState ? R.color.green_primary : R.color.warning_text
        ));
    }

    private void persistScan(Double saveLatitude, Double saveLongitude) {
        String imagePath = imageUri.toString();

        String speciesName = "Unknown";
        String notes = "Scanned image";

        if (detectionResult != null && detectionResult.getClassName() != null) {
            speciesName = formatSpeciesName(detectionResult.getClassName());
            if (overrideCommonName != null && !overrideCommonName.trim().isEmpty()) {
                speciesName = overrideCommonName.trim();
            }
            String desc = detectionResult.getDescription();
            String sci = overrideScientificName != null && !overrideScientificName.trim().isEmpty()
                    ? overrideScientificName.trim()
                    : detectionResult.getScientificName();
            if (sci != null && !sci.trim().isEmpty()) {
                notes = "Scientific name: " + sci.trim() + "\n\n" + getDisplayText(desc, "");
            } else {
                notes = getDisplayText(desc, "Scanned image");
            }
        }

        DatabaseHelper dbHelper = new DatabaseHelper(this);
        long scanId;

        if (isFromCamera && saveLatitude != null && saveLongitude != null) {
            scanId = dbHelper.insertScan(imagePath, speciesName, notes, saveLatitude, saveLongitude);
        } else {
            scanId = dbHelper.insertScan(imagePath, speciesName, notes);
        }

        if (scanId > 0) {
            // Cloud backup: best-effort metadata sync so reinstall can restore saved scans.
            UserScansRepository.onLocalScanSaved(this, (int) scanId);

            String message = isFromCamera && saveLatitude != null && saveLongitude != null
                    ? "Scan saved with location successfully"
                    : "Scan saved successfully";
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(this, history.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finishWithSharedAxis();
        } else {
            Toast.makeText(this, "Failed to save scan", Toast.LENGTH_SHORT).show();
        }
    }

    private void finishWithSharedAxis() {
        finish();
        // Normal back navigation: shared-axis horizontal (pop)
        overridePendingTransition(R.anim.shared_axis_x_pop_enter, R.anim.shared_axis_x_pop_exit);
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executorService != null) {
            executorService.shutdown();
        }
        if (classifier != null) {
            classifier.close();
        }
    }
}