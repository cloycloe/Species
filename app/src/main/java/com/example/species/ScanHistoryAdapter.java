package com.example.species;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ScanHistoryAdapter extends RecyclerView.Adapter<ScanHistoryAdapter.ScanViewHolder> {

    private List<ScanItem> scanList;
    private OnItemClickListener listener;
    private OnEditClickListener editListener;
    private OnDeleteClickListener deleteListener;

    public interface OnItemClickListener {
        void onItemClick(ScanItem scan);
    }

    public interface OnEditClickListener {
        void onEditClick(ScanItem scan);
    }

    public interface OnDeleteClickListener {
        void onDeleteClick(ScanItem scan);
    }

    public ScanHistoryAdapter(List<ScanItem> scanList, OnItemClickListener listener, 
                              OnEditClickListener editListener, OnDeleteClickListener deleteListener) {
        this.scanList = scanList;
        this.listener = listener;
        this.editListener = editListener;
        this.deleteListener = deleteListener;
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

    public void updateList(List<ScanItem> newList) {
        this.scanList = newList;
        notifyDataSetChanged();
    }

    class ScanViewHolder extends RecyclerView.ViewHolder {
        private ImageView ivScanImage;
        private TextView tvSpeciesName;
        private TextView tvScanDate;
        private TextView tvSyncStatus;
        private TextView tvNotes;
        private TextView tvLocation;
        private ImageButton btnEdit;
        private ImageButton btnDelete;

        public ScanViewHolder(@NonNull View itemView) {
            super(itemView);
            ivScanImage = itemView.findViewById(R.id.ivScanImage);
            tvSpeciesName = itemView.findViewById(R.id.tvSpeciesName);
            tvScanDate = itemView.findViewById(R.id.tvScanDate);
            tvSyncStatus = itemView.findViewById(R.id.tvSyncStatus);
            tvNotes = itemView.findViewById(R.id.tvNotes);
            tvLocation = itemView.findViewById(R.id.tvLocation);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);

            itemView.setOnClickListener(v -> {
                if (listener == null || scanList == null) return;
                int pos = getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= scanList.size()) return;
                listener.onItemClick(scanList.get(pos));
            });

            if (btnEdit != null) {
                btnEdit.setOnClickListener(v -> {
                    if (editListener == null || scanList == null) return;
                    int pos = getBindingAdapterPosition();
                    if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= scanList.size()) return;
                    editListener.onEditClick(scanList.get(pos));
                });
            }

            if (btnDelete != null) {
                btnDelete.setOnClickListener(v -> {
                    if (deleteListener == null || scanList == null) return;
                    int pos = getBindingAdapterPosition();
                    if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= scanList.size()) return;
                    deleteListener.onDeleteClick(scanList.get(pos));
                });
            }
        }

        public void bind(ScanItem scan) {
            tvSpeciesName.setText(scan.getSpeciesName());
            
            // Format date
            try {
                long timestamp = Long.parseLong(scan.getScanDate());
                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault());
                tvScanDate.setText(sdf.format(new Date(timestamp)));
            } catch (Exception e) {
                tvScanDate.setText("Unknown date");
            }

            if (tvSyncStatus != null) {
                int state = scan != null ? scan.getSyncState() : DatabaseHelper.SCAN_SYNC_PENDING;
                if (state == DatabaseHelper.SCAN_SYNC_SYNCED) {
                    tvSyncStatus.setText("Synced");
                    tvSyncStatus.setTextColor(0xFF1F6B4F);
                } else if (state == DatabaseHelper.SCAN_SYNC_UPLOADING) {
                    tvSyncStatus.setText("Uploading…");
                    tvSyncStatus.setTextColor(0xFF607066);
                } else if (state == DatabaseHelper.SCAN_SYNC_FAILED) {
                    tvSyncStatus.setText("Sync failed (will retry)");
                    tvSyncStatus.setTextColor(0xFFD8584B);
                } else {
                    tvSyncStatus.setText("Saved locally (waiting for sync)");
                    tvSyncStatus.setTextColor(0xFF607066);
                }
            }

            // Set notes
            if (scan.getNotes() != null && !scan.getNotes().isEmpty()) {
                tvNotes.setText(scan.getNotes());
            } else {
                tvNotes.setText("No notes");
            }

            tvLocation.setText(formatLocation(scan));

            // Only admins should see edit/delete actions. User history passes null listeners.
            if (btnEdit != null) {
                btnEdit.setVisibility(editListener == null ? View.GONE : View.VISIBLE);
            }
            if (btnDelete != null) {
                btnDelete.setVisibility(deleteListener == null ? View.GONE : View.VISIBLE);
            }

            // Load image
            loadImage(scan.getImagePath());
        }

        private void loadImage(String imagePath) {
            if (imagePath == null || imagePath.isEmpty()) {
                // Clear stale recycled image; show a neutral placeholder.
                ivScanImage.setImageResource(R.drawable.hmslogo2);
                return;
            }
            try {
                String p = imagePath.trim();
                if (p.startsWith("http://") || p.startsWith("https://")) {
                    Glide.with(itemView).load(p).centerCrop().into(ivScanImage);
                    return;
                }
                Object model;
                if (p.startsWith("content://") || p.startsWith("file://")) {
                    model = Uri.parse(p);
                } else {
                    model = new File(p);
                }
                Glide.with(itemView).load(model).centerCrop().into(ivScanImage);
            } catch (Exception ignored) {
                ivScanImage.setImageResource(R.drawable.hmslogo2);
            }
        }

        private String formatLocation(ScanItem scan) {
            if (scan.getLatitude() == null || scan.getLongitude() == null) {
                return "No saved location";
            }
            return String.format(
                    Locale.getDefault(),
                    "Lat %.5f, Lon %.5f",
                    scan.getLatitude(),
                    scan.getLongitude()
            );
        }
    }
}