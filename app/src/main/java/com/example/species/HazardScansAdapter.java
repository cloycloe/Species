package com.example.species;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class HazardScansAdapter extends RecyclerView.Adapter<HazardScansAdapter.ScanViewHolder> {

    private List<ScanItem> scanList;

    public HazardScansAdapter(List<ScanItem> scanList) {
        this.scanList = scanList;
    }

    @NonNull
    @Override
    public ScanViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_scan_history, parent, false);
        return new ScanViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ScanViewHolder holder, int position) {
        ScanItem scan = scanList.get(position);
        holder.bind(scan);
    }

    @Override
    public int getItemCount() {
        return scanList != null ? scanList.size() : 0;
    }

    static class ScanViewHolder extends RecyclerView.ViewHolder {
        private ImageView ivScanImage;
        private TextView tvSpeciesName;
        private TextView tvScanDate;
        private TextView tvNotes;

        public ScanViewHolder(@NonNull View itemView) {
            super(itemView);
            ivScanImage = itemView.findViewById(R.id.ivScanImage);
            tvSpeciesName = itemView.findViewById(R.id.tvSpeciesName);
            tvScanDate = itemView.findViewById(R.id.tvScanDate);
            tvNotes = itemView.findViewById(R.id.tvNotes);
            
            // Hide edit and delete buttons for hazard zone view
            itemView.findViewById(R.id.btnEdit).setVisibility(View.GONE);
            itemView.findViewById(R.id.btnDelete).setVisibility(View.GONE);
        }

        public void bind(ScanItem scan) {
            // Load image
            loadImage(scan.getImagePath());
            
            // Set species name
            String speciesName = scan.getSpeciesName() != null && !scan.getSpeciesName().isEmpty()
                ? scan.getSpeciesName()
                : "Unknown Species";
            tvSpeciesName.setText(speciesName);
            
            // Set date
            try {
                long time = Long.parseLong(scan.getScanDate());
                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault());
                tvScanDate.setText(sdf.format(new Date(time)));
            } catch (Exception e) {
                tvScanDate.setText(scan.getScanDate());
            }
            
            // Set notes
            if (scan.getNotes() != null && !scan.getNotes().isEmpty()) {
                tvNotes.setText(scan.getNotes());
                tvNotes.setVisibility(View.VISIBLE);
            } else {
                tvNotes.setVisibility(View.GONE);
            }
        }

        private void loadImage(String imagePath) {
            if (imagePath == null || imagePath.isEmpty()) {
                return;
            }
            
            try {
                // First try to load as file path (most common case)
                if (!imagePath.startsWith("content://") && !imagePath.startsWith("file://")) {
                    // Direct file path
                    File imageFile = new File(imagePath);
                    if (imageFile.exists()) {
                        Bitmap bitmap = BitmapFactory.decodeFile(imagePath);
                        if (bitmap != null) {
                            ivScanImage.setImageBitmap(bitmap);
                            return;
                        }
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
                
                InputStream inputStream = itemView.getContext().getContentResolver().openInputStream(imageUri);
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                if (bitmap != null) {
                    ivScanImage.setImageBitmap(bitmap);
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
                            ivScanImage.setImageBitmap(bitmap);
                        }
                    }
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}