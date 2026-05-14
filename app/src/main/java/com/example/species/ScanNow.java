package com.example.species;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.view.View;
import androidx.cardview.widget.CardView;

public class ScanNow extends AppCompatActivity {

    private CardView cardCamera;
    private CardView cardGallery;
    private com.google.android.material.card.MaterialCardView cardDocument;
    
    private ActivityResultLauncher<Intent> cameraLauncher;
    private ActivityResultLauncher<Intent> galleryLauncher;
    private ActivityResultLauncher<String> permissionLauncher;
    
    private boolean pendingCameraAction = false;
    private boolean pendingGalleryAction = false;
    private Uri cameraImageUri;
    private boolean isExternalFlowActive = false;
    
    // Location services
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private Double capturedLatitude;
    private Double capturedLongitude;

    // TensorFlow classification
    private java.util.concurrent.ExecutorService classifierExecutor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_scan_now);
        if (SessionManager.redirectSpeciesManagerToAdmin(this)) {
            return;
        }

        // Hide action bar
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Initialize views
        cardCamera = findViewById(R.id.cardCamera);
        cardGallery = findViewById(R.id.cardGallery);
        cardDocument = findViewById(R.id.cardDocument);
        BottomNavHelper.setup(this, R.id.nav_scan);
        
        // Initialize location services
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        initializeLocationCallback();

        // Executor for running classification in background
        classifierExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
        
        // Initialize activity result launchers
        initializeLaunchers();
        
        // Set click listeners
        cardCamera.setOnClickListener(v -> openCamera());
        cardGallery.setOnClickListener(v -> openGallery());
        if (cardDocument != null) {
            cardDocument.setOnClickListener(v ->
                    startActivity(new Intent(ScanNow.this, DocumentSpeciesActivity.class)));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    private void initializeLocationCallback() {
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if (locationResult != null && locationResult.getLastLocation() != null) {
                    Location location = locationResult.getLastLocation();
                    capturedLatitude = location.getLatitude();
                    capturedLongitude = location.getLongitude();
                    // Stop location updates after getting location
                    fusedLocationClient.removeLocationUpdates(locationCallback);
                }
            }
        };
    }

    private void getCurrentLocation() {
        // Check location permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
                != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) 
                != PackageManager.PERMISSION_GRANTED) {
            // Request location permission
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
            return;
        }

        try {
            // Create location request
            LocationRequest locationRequest = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                    .setWaitForAccurateLocation(false)
                    .setMinUpdateIntervalMillis(2000)
                    .setMaxUpdateDelayMillis(10000)
                    .build();

            // Request location updates
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper());
        } catch (SecurityException e) {
            e.printStackTrace();
            Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show();
        }
    }

    private void initializeLaunchers() {
        // Camera launcher
        cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                isExternalFlowActive = false;
                if (result.getResultCode() == RESULT_OK) {
                    getCurrentLocation();
                    Uri uriToUse = null;
                    if (cameraImageUri != null) {
                        uriToUse = cameraImageUri;
                    } else if (result.getData() != null) {
                        Bitmap photo = (Bitmap) result.getData().getExtras().get("data");
                        if (photo != null) {
                            Uri saved = saveBitmapToFile(photo);
                            if (saved != null) uriToUse = saved;
                        }
                    }
                    if (uriToUse != null) {
                        Toast.makeText(this, "Detecting object...", Toast.LENGTH_SHORT).show();
                        runClassificationAndOpenPreview(uriToUse, true);
                    } else {
                        Toast.makeText(this, "Failed to get image", Toast.LENGTH_SHORT).show();
                    }
                } else {
                }
            }
        );

        // Gallery launcher
        galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                isExternalFlowActive = false;
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri selectedImage = result.getData().getData();
                    if (selectedImage != null) {
                        // Gallery images often have no GPS. Best-effort: attach current device location.
                        tryCaptureCurrentLocation();
                        Toast.makeText(this, "Detecting object...", Toast.LENGTH_SHORT).show();
                        runClassificationAndOpenPreview(selectedImage, false);
                    }
                }
            }
        );

        // Permission launcher
        permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                isExternalFlowActive = false;
                if (isGranted) {
                    if (pendingCameraAction) {
                        pendingCameraAction = false;
                        openCamera();
                    } else if (pendingGalleryAction) {
                        pendingGalleryAction = false;
                        openGallery();
                    } else {
                        // Location permission granted, get location
                        getCurrentLocation();
                    }
                } else {
                    Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show();
                    pendingCameraAction = false;
                    pendingGalleryAction = false;
                }
            }
        );
    }


    private void openCamera() {
        // Check camera permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) 
                != PackageManager.PERMISSION_GRANTED) {
            isExternalFlowActive = true;
            pendingCameraAction = true;
            permissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }

        // Create a file to save the full-size image
        try {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            String imageFileName = "JPEG_" + timeStamp + ".jpg";
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            File imageFile = new File(storageDir, imageFileName);
            
            // Get URI using FileProvider
            try {
                cameraImageUri = FileProvider.getUriForFile(this, 
                    getApplicationContext().getPackageName() + ".fileprovider", 
                    imageFile);
            } catch (Exception e) {
                // Fallback to file:// URI
                cameraImageUri = Uri.fromFile(imageFile);
            }

            // Open camera with output URI for full-size image
            Intent cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            cameraIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try {
                isExternalFlowActive = true;
                if (cameraIntent.resolveActivity(getPackageManager()) != null) {
                    cameraLauncher.launch(cameraIntent);
                } else {
                    cameraLauncher.launch(Intent.createChooser(cameraIntent, "Take photo"));
                }
            } catch (Exception e) {
                isExternalFlowActive = false;
                Toast.makeText(this, "Camera not available", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            isExternalFlowActive = false;
            e.printStackTrace();
            Toast.makeText(this, "Failed to create image file", Toast.LENGTH_SHORT).show();
        }
    }

    private Uri saveBitmapToFile(Bitmap bitmap) {
        try {
            // Create a file to save the image
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            String imageFileName = "JPEG_" + timeStamp + ".jpg";
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            File imageFile = new File(storageDir, imageFileName);
            
            // Save bitmap to file
            FileOutputStream out = new FileOutputStream(imageFile);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out);
            out.flush();
            out.close();
            
            // Return URI using FileProvider for better security
            return FileProvider.getUriForFile(this, 
                getApplicationContext().getPackageName() + ".fileprovider", 
                imageFile);
        } catch (Exception e) {
            e.printStackTrace();
            // Fallback to file:// URI if FileProvider fails
            try {
                String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
                String imageFileName = "JPEG_" + timeStamp + ".jpg";
                File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                File imageFile = new File(storageDir, imageFileName);
                FileOutputStream out = new FileOutputStream(imageFile);
                bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out);
                out.flush();
                out.close();
                return Uri.fromFile(imageFile);
            } catch (IOException ex) {
                ex.printStackTrace();
                return null;
            }
        }
    }

    /** Load bitmap from URI (content or file). */
    private Bitmap loadBitmapFromUri(Uri uri) {
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) return null;
            Bitmap b = BitmapFactory.decodeStream(is);
            try { is.close(); } catch (IOException ignored) {}
            return b;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    /** Run TensorFlow classification on the image, then open ImagePreview with result. */
    private void runClassificationAndOpenPreview(Uri imageUri, boolean isFromCamera) {
        classifierExecutor.execute(() -> {
            Bitmap bitmap = loadBitmapFromUri(imageUri);
            if (bitmap == null) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
                });
                return;
            }
            SpeciesClassifier classifier = null;
            try {
                classifier = new SpeciesClassifier(this);
                SpeciesClassifier.DetectionResult detectionResult = classifier.classify(bitmap);
                Double lat = capturedLatitude;
                Double lng = capturedLongitude;
                runOnUiThread(() -> {
                    openPreviewWithResult(imageUri, isFromCamera, detectionResult, lat, lng);
                    capturedLatitude = null;
                    capturedLongitude = null;
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    openPreviewWithResult(imageUri, isFromCamera, null, capturedLatitude, capturedLongitude);
                    capturedLatitude = null;
                    capturedLongitude = null;
                    Toast.makeText(this, "Detection failed, you can still save.", Toast.LENGTH_SHORT).show();
                });
            } finally {
                if (classifier != null) classifier.close();
            }
        });
    }

    /** Open ImagePreview and pass detection result via intent extras. */
    private void openPreviewWithResult(Uri imageUri, boolean isFromCamera,
                                      SpeciesClassifier.DetectionResult result,
                                      Double lat, Double lng) {
        Intent intent = new Intent(this, ImagePreview.class);
        intent.putExtra("imageUri", imageUri);
        intent.putExtra("isFromCamera", isFromCamera);
        if (lat != null && lng != null) {
            intent.putExtra("latitude", lat);
            intent.putExtra("longitude", lng);
        }
        if (result != null) {
            intent.putExtra("detectedClassName", result.getClassName());
            intent.putExtra("detectedDescription", result.getDescription());
            if (result.getConfidencePercent() != null) {
                intent.putExtra("confidencePercent", result.getConfidencePercent());
            }
            if (result.getScientificName() != null) intent.putExtra("detectedScientificName", result.getScientificName());
            if (result.getHabitat() != null) intent.putExtra("detectedHabitat", result.getHabitat());
            if (result.getCharacteristics() != null) intent.putExtra("detectedCharacteristics", result.getCharacteristics());
        }
        startActivity(intent);
        // Normal forward navigation: shared-axis horizontal
        overridePendingTransition(R.anim.shared_axis_x_enter, R.anim.shared_axis_x_exit);
    }

    private void openGallery() {
        // For Android 13+ (API 33+), we can use the photo picker without permission
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            Intent galleryIntent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            galleryIntent.setType("image/*");
            try {
                isExternalFlowActive = true;
                if (galleryIntent.resolveActivity(getPackageManager()) != null) {
                    galleryLauncher.launch(galleryIntent);
                } else {
                    galleryLauncher.launch(Intent.createChooser(galleryIntent, "Choose image"));
                }
            } catch (Exception e) {
                isExternalFlowActive = false;
                Toast.makeText(this, "Gallery not available", Toast.LENGTH_SHORT).show();
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) 
                    != PackageManager.PERMISSION_GRANTED) {
                isExternalFlowActive = true;
                pendingGalleryAction = true;
                permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE);
                return;
            }
            Intent galleryIntent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            galleryIntent.setType("image/*");
            try {
                isExternalFlowActive = true;
                if (galleryIntent.resolveActivity(getPackageManager()) != null) {
                    galleryLauncher.launch(galleryIntent);
                } else {
                    galleryLauncher.launch(Intent.createChooser(galleryIntent, "Choose image"));
                }
            } catch (Exception e) {
                isExternalFlowActive = false;
                Toast.makeText(this, "Gallery not available", Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** Best-effort location for gallery picks (does not prompt for permission). */
    private void tryCaptureCurrentLocation() {
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            CancellationTokenSource cts = new CancellationTokenSource();
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.getToken())
                    .addOnSuccessListener(loc -> {
                        if (loc != null) {
                            capturedLatitude = loc.getLatitude();
                            capturedLongitude = loc.getLongitude();
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (classifierExecutor != null) {
            classifierExecutor.shutdown();
        }
    }
}