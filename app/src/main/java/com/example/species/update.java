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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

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

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class update extends AppCompatActivity {

    private RecyclerView recyclerViewScans;
    private TextView tvEmpty;
    private DatabaseHelper dbHelper;
    private ScanHistoryAdapter adapter;
    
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
        setContentView(R.layout.activity_update);
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Hide action bar to use custom header
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        findViewById(R.id.btnBackUpdate).setOnClickListener(v -> finish());

        SessionManager sessionManager = new SessionManager(this);
        if (!sessionManager.isSpeciesManager()) {
            Toast.makeText(this, "Admin access is required for Update Species.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        // Update Species is no longer a main admin tab — it's accessible only from
        // Admin Settings as a maintenance tool, so we don't wire the bottom nav here.

        // Initialize views
        recyclerViewScans = findViewById(R.id.recyclerViewScans);
        tvEmpty = findViewById(R.id.tvEmpty);

        // Initialize database
        dbHelper = new DatabaseHelper(this);

        // Setup RecyclerView
        recyclerViewScans.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ScanHistoryAdapter(null, 
            scan -> {
                // Handle item click - you can open detail view here
                Toast.makeText(this, "Scan: " + scan.getSpeciesName(), Toast.LENGTH_SHORT).show();
            },
            scan -> {
                // Handle edit click
                showEditDialog(scan);
            },
            scan -> {
                // Handle delete click
                showDeleteConfirmation(scan);
            }
        );
        recyclerViewScans.setAdapter(adapter);

        // Initialize activity result launchers
        initializeLaunchers();
        
        // Load captured scans
        loadScans();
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
    
    private void updateImagePreview() {
        // This will be called from the dialog context
        // We'll handle it in showEditDialog
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh list when returning to this activity
        loadScans();
    }

    private void loadScans() {
        List<ScanItem> scanList = dbHelper.getAllScans();
        
        if (scanList.isEmpty()) {
            recyclerViewScans.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            recyclerViewScans.setVisibility(View.VISIBLE);
            tvEmpty.setVisibility(View.GONE);
            adapter.updateList(scanList);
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
            loadScans(); // Refresh list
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
                if ((cloudId == null || cloudId.isEmpty()) && ownerUid != null && !ownerUid.isEmpty()) {
                    cloudId = "scan_" + scan.getId();
                }
                dbHelper.deleteScan(scan.getId());
                UserScansRepository.notifyScanDeleted(update.this, ownerUid, cloudId);
                Toast.makeText(this, "Scan deleted successfully", Toast.LENGTH_SHORT).show();
                loadScans(); // Refresh list
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}