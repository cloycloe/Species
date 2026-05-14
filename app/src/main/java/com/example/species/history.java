package com.example.species;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.LinkedHashSet;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class history extends AppCompatActivity {

    private RecyclerView recyclerViewHistory;
    private TextView tvEmpty;
    private DatabaseHelper dbHelper;
    private ScanHistoryAdapter adapter;
    private MaterialButton btnMyCaptures;
    private MaterialButton btnHistorySyncNow;
    private TextView tvHistoryLastSync;
    private SwipeRefreshLayout swipeRefresh;

    private TextInputEditText etSearch;
    private ChipGroup chipGroupSpecies;
    private HorizontalScrollView speciesChipScroll;
    /** Full list loaded from DB (unfiltered). */
    private List<ScanItem> allScans = new ArrayList<>();
    /** Species name used by the chip filter, or null for "All". */
    private String selectedSpeciesFilter = null;
    private String currentQuery = "";
    
    private ActivityResultLauncher<Intent> cameraLauncher;
    private ActivityResultLauncher<Intent> galleryLauncher;
    private ActivityResultLauncher<String> permissionLauncher;
    
    private Uri selectedImageUri;
    private ScanItem currentEditingScan;
    private ImageView currentImageView;
    private AlertDialog currentEditDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_history);
        if (SessionManager.redirectSpeciesManagerToAdmin(this)) {
            return;
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Hide action bar to use custom header
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        // Initialize views
        recyclerViewHistory = findViewById(R.id.recyclerViewHistory);
        tvEmpty = findViewById(R.id.tvEmpty);
        etSearch = findViewById(R.id.etSearchHistory);
        chipGroupSpecies = findViewById(R.id.chipGroupSpecies);
        speciesChipScroll = findViewById(R.id.speciesChipScroll);
        btnMyCaptures = findViewById(R.id.btnMyCaptures);
        btnHistorySyncNow = findViewById(R.id.btnHistorySyncNow);
        tvHistoryLastSync = findViewById(R.id.tvHistoryLastSync);
        swipeRefresh = findViewById(R.id.swipeRefreshHistory);
        BottomNavHelper.setup(this, R.id.nav_history);

        if (btnHistorySyncNow != null) {
            btnHistorySyncNow.setOnClickListener(v -> {
                try { SyncStatusPrefs.setLastSyncAttemptNow(getApplicationContext()); } catch (Exception ignored) {}
                try { OfflineCapturesRepository.syncBestEffort(getApplicationContext()); } catch (Exception ignored) {}
                try { UserScansRepository.syncBestEffort(getApplicationContext()); } catch (Exception ignored) {}
                Toast.makeText(this, "Syncing…", Toast.LENGTH_SHORT).show();
                refreshLastSyncLabel();
                loadScanHistory();
            });
        }

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(() -> {
                refreshLastSyncLabel();
                loadScanHistory();
                swipeRefresh.setRefreshing(false);
            });
        }

        setupSearchAndFilter();

        if (btnMyCaptures != null) {
            btnMyCaptures.setOnClickListener(v ->
                    startActivity(new Intent(history.this, MyCapturesActivity.class)));
        }

        // Initialize database
        dbHelper = new DatabaseHelper(this);

        // Setup RecyclerView
        recyclerViewHistory.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ScanHistoryAdapter(
                null,
                scan -> {
                    // Tapping a saved scan should do something useful: show the saved photo.
                    try {
                        if (scan != null && scan.getImagePath() != null && !scan.getImagePath().trim().isEmpty()) {
                            PhotoViewer.show(history.this, scan.getImagePath().trim());
                        } else {
                            Toast.makeText(this, "No photo available for this scan", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception e) {
                        Toast.makeText(this, "Unable to open photo", Toast.LENGTH_SHORT).show();
                    }
                },
                null,
                this::showDeleteConfirmation
        );
        recyclerViewHistory.setAdapter(adapter);

        // Load scan history
        refreshLastSyncLabel();
        loadScanHistory();
    }

    private void refreshLastSyncLabel() {
        if (tvHistoryLastSync == null) return;
        long cap = 0L;
        long scan = 0L;
        long attempt = 0L;
        try {
            cap = SyncStatusPrefs.getLastCaptureSyncAt(getApplicationContext());
            scan = SyncStatusPrefs.getLastScanSyncAt(getApplicationContext());
            attempt = SyncStatusPrefs.getLastSyncAttemptAt(getApplicationContext());
        } catch (Exception ignored) {}

        long show = Math.max(attempt, Math.max(cap, scan));
        if (show <= 0L) {
            tvHistoryLastSync.setText("Last sync: —");
            return;
        }
        tvHistoryLastSync.setText("Last sync: " + ObservationPicker.formatDateTime(Locale.getDefault(), show));
    }
    
    private void initializeLaunchers() {
        // Camera launcher
        cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Bitmap photo = (Bitmap) result.getData().getExtras().get("data");
                    if (photo != null) {
                        String savedPath = saveBitmapToPermanentFile(photo);
                        if (savedPath != null) {
                            selectedImageUri = Uri.parse(savedPath);
                            if (currentImageView != null) {
                                loadImageIntoView(savedPath, currentImageView);
                            }
                        }
                    }
                }
            }
        );

        // Gallery launcher
        galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri selectedImage = result.getData().getData();
                    if (selectedImage != null) {
                        // Copy gallery image to permanent location
                        String savedPath = copyImageToPermanentLocation(selectedImage);
                        if (savedPath != null) {
                            selectedImageUri = Uri.parse(savedPath);
                            if (currentImageView != null) {
                                loadImageIntoView(savedPath, currentImageView);
                            }
                        } else {
                            // Fallback to original URI if copy fails
                            selectedImageUri = selectedImage;
                            if (currentImageView != null) {
                                loadImageIntoView(selectedImage.toString(), currentImageView);
                            }
                        }
                    }
                }
            }
        );

        // Permission launcher
        permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (!isGranted) {
                    Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show();
                }
            }
        );
    }
    
    private String saveBitmapToPermanentFile(Bitmap bitmap) {
        try {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            String imageFileName = "JPEG_" + timeStamp + ".jpg";
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (!storageDir.exists()) {
                storageDir.mkdirs();
            }
            File imageFile = new File(storageDir, imageFileName);
            
            FileOutputStream out = new FileOutputStream(imageFile);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out);
            out.flush();
            out.close();
            
            // Return absolute file path as string
            return imageFile.getAbsolutePath();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    
    private String copyImageToPermanentLocation(Uri sourceUri) {
        try {
            // Read the source image
            InputStream inputStream = getContentResolver().openInputStream(sourceUri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            if (inputStream != null) {
                inputStream.close();
            }
            
            if (bitmap != null) {
                // Save to permanent location
                return saveBitmapToPermanentFile(bitmap);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }
    
    private void loadImageIntoView(String imagePath, ImageView imageView) {
        if (imagePath == null || imagePath.isEmpty()) {
            return;
        }
        
        try {
            // First try to load as file path (most common case)
            if (!imagePath.startsWith("content://") && !imagePath.startsWith("file://")) {
                // Direct file path
                Bitmap bitmap = BitmapFactory.decodeFile(imagePath);
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap);
                    return;
                }
            }
            
            // Try as URI
            Uri imageUri;
            if (imagePath.startsWith("file://")) {
                imageUri = Uri.parse(imagePath);
            } else if (imagePath.startsWith("content://")) {
                imageUri = Uri.parse(imagePath);
            } else {
                // Assume it's a file path, convert to file URI
                imageUri = Uri.fromFile(new File(imagePath));
            }
            
            InputStream inputStream = getContentResolver().openInputStream(imageUri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            if (bitmap != null) {
                imageView.setImageBitmap(bitmap);
            }
            if (inputStream != null) {
                inputStream.close();
            }
        } catch (FileNotFoundException e) {
            // Try loading from file path directly as fallback
            try {
                File imageFile = new File(imagePath);
                if (imageFile.exists()) {
                    Bitmap bitmap = BitmapFactory.decodeFile(imagePath);
                    if (bitmap != null) {
                        imageView.setImageBitmap(bitmap);
                    }
                }
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLastSyncLabel();
        loadScanHistory();
    }

    private void loadScanHistory() {
        allScans = dbHelper.getAllScans();
        rebuildSpeciesChips(allScans);
        applyFilters();
    }

    private void setupSearchAndFilter() {
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    currentQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                    applyFilters();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
    }

    /** Rebuild the horizontal species chip row from the current dataset. */
    private void rebuildSpeciesChips(List<ScanItem> data) {
        if (chipGroupSpecies == null) return;

        LinkedHashSet<String> uniqueSpecies = new LinkedHashSet<>();
        for (ScanItem s : data) {
            if (s.getSpeciesName() != null && !s.getSpeciesName().trim().isEmpty()) {
                uniqueSpecies.add(s.getSpeciesName().trim());
            }
        }

        if (uniqueSpecies.isEmpty()) {
            chipGroupSpecies.removeAllViews();
            if (speciesChipScroll != null) speciesChipScroll.setVisibility(View.GONE);
            selectedSpeciesFilter = null;
            return;
        }

        if (speciesChipScroll != null) speciesChipScroll.setVisibility(View.VISIBLE);
        chipGroupSpecies.removeAllViews();

        Chip allChip = buildFilterChip("All", true);
        chipGroupSpecies.addView(allChip);
        for (String species : uniqueSpecies) {
            boolean isSelected = species.equalsIgnoreCase(selectedSpeciesFilter);
            chipGroupSpecies.addView(buildFilterChip(species, isSelected));
        }

        // If the previously selected species no longer exists (e.g. last one was deleted),
        // fall back to "All".
        if (selectedSpeciesFilter != null) {
            boolean stillExists = false;
            for (String species : uniqueSpecies) {
                if (species.equalsIgnoreCase(selectedSpeciesFilter)) {
                    stillExists = true;
                    break;
                }
            }
            if (!stillExists) {
                selectedSpeciesFilter = null;
                allChip.setChecked(true);
            }
        }

        chipGroupSpecies.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                // Never allow an empty selection — re-check "All".
                allChip.setChecked(true);
                return;
            }
            Chip checked = group.findViewById(checkedIds.get(0));
            if (checked == null) return;
            String text = checked.getText().toString();
            selectedSpeciesFilter = "All".equals(text) ? null : text;
            applyFilters();
        });
    }

    private Chip buildFilterChip(String text, boolean checked) {
        Chip chip = new Chip(this);
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(checked);
        chip.setChipBackgroundColorResource(R.color.white);
        chip.setChipStrokeWidth(getResources().getDisplayMetrics().density); // 1dp
        chip.setChipStrokeColorResource(R.color.stroke_soft);
        chip.setTextColor(getColor(R.color.text_primary));
        return chip;
    }

    /** Apply both text search and species chip filters on top of {@link #allScans}. */
    private void applyFilters() {
        List<ScanItem> filtered;
        if ((currentQuery == null || currentQuery.isEmpty()) && selectedSpeciesFilter == null) {
            filtered = allScans;
        } else {
            filtered = new ArrayList<>();
            for (ScanItem s : allScans) {
                if (selectedSpeciesFilter != null) {
                    if (s.getSpeciesName() == null
                            || !s.getSpeciesName().equalsIgnoreCase(selectedSpeciesFilter)) {
                        continue;
                    }
                }
                if (!currentQuery.isEmpty()) {
                    String haystack = ((s.getSpeciesName() != null ? s.getSpeciesName() : "") + " "
                            + (s.getNotes() != null ? s.getNotes() : ""))
                            .toLowerCase(Locale.getDefault());
                    if (!haystack.contains(currentQuery)) {
                        continue;
                    }
                }
                filtered.add(s);
            }
        }

        if (allScans.isEmpty()) {
            recyclerViewHistory.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
            tvEmpty.setText("No saved scans yet.\nYour identified species will appear here.");
        } else if (filtered.isEmpty()) {
            recyclerViewHistory.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
            tvEmpty.setText("No scans match your search.\nTry a different keyword or filter.");
        } else {
            recyclerViewHistory.setVisibility(View.VISIBLE);
            tvEmpty.setVisibility(View.GONE);
            adapter.updateList(filtered);
        }
    }

    private void showEditDialog(ScanItem scan) {
        currentEditingScan = scan;
        selectedImageUri = null; // Reset selected image
        
        LayoutInflater inflater = LayoutInflater.from(this);
        View dialogView = inflater.inflate(R.layout.dialog_edit_scan, null);

        ImageView ivCurrentImage = dialogView.findViewById(R.id.ivCurrentImage);
        MaterialButton btnChangeImage = dialogView.findViewById(R.id.btnChangeImage);
        TextInputEditText etSpeciesName = dialogView.findViewById(R.id.etSpeciesName);
        TextInputEditText etNotes = dialogView.findViewById(R.id.etNotes);

        // Store reference for image updates
        currentImageView = ivCurrentImage;

        // Load and display current image
        loadImageIntoView(scan.getImagePath(), ivCurrentImage);

        // Set current values
        etSpeciesName.setText(scan.getSpeciesName());
        if (scan.getNotes() != null && !scan.getNotes().isEmpty()) {
            etNotes.setText(scan.getNotes());
        }

        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancel);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSave);

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create();
        
        currentEditDialog = dialog;

        // Change Image button click
        btnChangeImage.setOnClickListener(v -> showImageSourceDialog());

        btnCancel.setOnClickListener(v -> {
            selectedImageUri = null;
            currentImageView = null;
            currentEditDialog = null;
            dialog.dismiss();
        });

        btnSave.setOnClickListener(v -> {
            String speciesName = etSpeciesName.getText().toString().trim();
            String notes = etNotes.getText().toString().trim();

            if (speciesName.isEmpty()) {
                Toast.makeText(this, "Species name cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }

            // Update in database - include image path if changed
            String imagePath;
            if (selectedImageUri != null) {
                // Get the absolute path from URI
                if (selectedImageUri.getScheme() != null && selectedImageUri.getScheme().equals("file")) {
                    imagePath = selectedImageUri.getPath();
                } else if (selectedImageUri.getScheme() != null && selectedImageUri.getScheme().equals("content")) {
                    // For content URIs, try to get the file path or copy to permanent location
                    String savedPath = copyImageToPermanentLocation(selectedImageUri);
                    imagePath = savedPath != null ? savedPath : selectedImageUri.toString();
                } else {
                    // Already a file path string
                    imagePath = selectedImageUri.toString();
                }
            } else {
                imagePath = scan.getImagePath();
            }
            dbHelper.updateScan(scan.getId(), imagePath, speciesName, notes);
            Toast.makeText(this, "Scan updated successfully", Toast.LENGTH_SHORT).show();
            
            selectedImageUri = null;
            currentImageView = null;
            currentEditDialog = null;
            dialog.dismiss();
            loadScanHistory(); // Refresh list
        });

        dialog.show();
        
        // Adjust dialog window size
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.9),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }
    
    private void showImageSourceDialog() {
        LayoutInflater inflater = LayoutInflater.from(this);
        View dialogView = inflater.inflate(R.layout.dialog_image_source, null);

        androidx.cardview.widget.CardView cardCamera = dialogView.findViewById(R.id.cardCamera);
        androidx.cardview.widget.CardView cardGallery = dialogView.findViewById(R.id.cardGallery);

        AlertDialog imageSourceDialog = new AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create();

        cardCamera.setOnClickListener(v -> {
            imageSourceDialog.dismiss();
            openCamera();
        });

        cardGallery.setOnClickListener(v -> {
            imageSourceDialog.dismiss();
            openGallery();
        });

        imageSourceDialog.show();
        
        if (imageSourceDialog.getWindow() != null) {
            imageSourceDialog.getWindow().setLayout(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.9),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }
    
    private void openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) 
                != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }

        Intent cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (cameraIntent.resolveActivity(getPackageManager()) != null) {
            cameraLauncher.launch(cameraIntent);
        } else {
            Toast.makeText(this, "Camera not available", Toast.LENGTH_SHORT).show();
        }
    }

    private void openGallery() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            Intent galleryIntent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            galleryIntent.setType("image/*");
            if (galleryIntent.resolveActivity(getPackageManager()) != null) {
                galleryLauncher.launch(galleryIntent);
            } else {
                Toast.makeText(this, "Gallery not available", Toast.LENGTH_SHORT).show();
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) 
                    != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE);
                return;
            }

            Intent galleryIntent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            galleryIntent.setType("image/*");
            if (galleryIntent.resolveActivity(getPackageManager()) != null) {
                galleryLauncher.launch(galleryIntent);
            } else {
                Toast.makeText(this, "Gallery not available", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showDeleteConfirmation(ScanItem scan) {
        new AlertDialog.Builder(this)
            .setTitle("Delete Scan")
            .setMessage("Are you sure you want to delete this scan?")
            .setPositiveButton("Delete", (dialog, which) -> {
                String cloudId = dbHelper.getScanCloudId(scan.getId());
                String ownerUid = dbHelper.getScanOwnerUid(scan.getId());
                if (ownerUid == null || ownerUid.isEmpty()) {
                    FirebaseUser fu = FirebaseAuth.getInstance().getCurrentUser();
                    if (fu != null) ownerUid = fu.getUid();
                }
                // Same id as pushPending uses before setScanCloudId runs (async upload).
                if ((cloudId == null || cloudId.isEmpty()) && ownerUid != null && !ownerUid.isEmpty()) {
                    cloudId = "scan_" + scan.getId();
                }
                dbHelper.deleteScan(scan.getId());
                UserScansRepository.notifyScanDeleted(history.this, ownerUid, cloudId);
                Toast.makeText(this, "Scan deleted successfully", Toast.LENGTH_SHORT).show();
                loadScanHistory(); // Refresh list
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

}