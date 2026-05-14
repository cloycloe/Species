package com.example.species;

import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Bundle;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.bumptech.glide.Glide;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MyCapturesActivity extends AppCompatActivity {

    private TextView tvCount;
    private TextView tvLastSync;
    private TextView tvEmpty;
    private LinearLayout container;
    private SwipeRefreshLayout swipeRefresh;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastAutoRefreshAt = 0L;
    private final Runnable debouncedRefresh = this::load;
    private final BroadcastReceiver pendingSyncReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            // Only refresh if we're visible; receiver is registered in onResume and removed in onPause.
            long now = System.currentTimeMillis();
            // Debounce bursts (e.g., several pending uploads finishing at once).
            if (now - lastAutoRefreshAt < 1200L) {
                mainHandler.removeCallbacks(debouncedRefresh);
                mainHandler.postDelayed(debouncedRefresh, 1200L);
                return;
            }
            lastAutoRefreshAt = now;
            mainHandler.post(debouncedRefresh);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_captures);
        if (SessionManager.redirectSpeciesManagerToAdmin(this)) {
            return;
        }

        if (getSupportActionBar() != null) getSupportActionBar().hide();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BottomNavHelper.setup(this, R.id.nav_history);

        tvCount = findViewById(R.id.tvMyCapturesCount);
        tvLastSync = findViewById(R.id.tvMyCapturesLastSync);
        tvEmpty = findViewById(R.id.tvEmptyMyCaptures);
        container = findViewById(R.id.containerMyCaptures);
        swipeRefresh = findViewById(R.id.swipeRefreshMyCaptures);

        findViewById(R.id.btnBackMyCaptures).setOnClickListener(v -> finish());

        MaterialButton btnSyncNow = findViewById(R.id.btnMyCapturesSyncNow);
        if (btnSyncNow != null) {
            btnSyncNow.setOnClickListener(v -> {
                try { SyncStatusPrefs.setLastSyncAttemptNow(getApplicationContext()); } catch (Exception ignored) {}
                try { OfflineCapturesRepository.syncBestEffort(getApplicationContext()); } catch (Exception ignored) {}
                try { UserScansRepository.syncBestEffort(getApplicationContext()); } catch (Exception ignored) {}
                Toast.makeText(this, "Syncing…", Toast.LENGTH_SHORT).show();
                refreshLastSyncLabel();
                load();
            });
        }

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(this::load);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            registerReceiver(pendingSyncReceiver,
                    new IntentFilter(OfflineCapturesRepository.ACTION_PENDING_CAPTURE_SYNC_CHANGED));
        } catch (Exception ignored) {}
        refreshLastSyncLabel();
        load();
    }

    @Override
    protected void onPause() {
        try { mainHandler.removeCallbacks(debouncedRefresh); } catch (Exception ignored) {}
        try { unregisterReceiver(pendingSyncReceiver); } catch (Exception ignored) {}
        super.onPause();
    }

    private void load() {
        if (swipeRefresh != null) swipeRefresh.setRefreshing(true);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Please sign in to view captures.", Toast.LENGTH_SHORT).show();
            if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
            finish();
            return;
        }

        // Best-effort: upload any offline captures first.
        try { OfflineCapturesRepository.syncBestEffort(getApplicationContext()); } catch (Exception ignored) {}
        refreshLastSyncLabel();

        CapturesRepository.listForUser(user.getUid(), new CapturesRepository.ListCallback() {
            @Override
            public void onSuccess(List<CaptureItem> items) {
                runOnUiThread(() -> {
                    render(items, user.getUid());
                    if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    Toast.makeText(MyCapturesActivity.this,
                            TextUtils.isEmpty(message) ? "Failed to load captures." : message,
                            Toast.LENGTH_SHORT).show();
                    render(new ArrayList<>(), user.getUid());
                    if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                });
            }
        });
    }

    private void refreshLastSyncLabel() {
        if (tvLastSync == null) return;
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
            tvLastSync.setText("Last sync: —");
            return;
        }
        tvLastSync.setText("Last sync: " + ObservationPicker.formatDateTime(Locale.getDefault(), show));
    }

    private void render(List<CaptureItem> items, String uid) {
        if (items == null) items = new ArrayList<>();

        container.removeAllViews();

        // Prepend local pending captures (offline-first queue).
        List<DatabaseHelper.PendingCaptureRow> pending = new ArrayList<>();
        try { pending = new DatabaseHelper(this).listPendingCapturesForUser(uid); } catch (Exception ignored) {}

        int totalCount = items.size() + (pending != null ? pending.size() : 0);
        tvCount.setText(totalCount == 1 ? "1 capture" : (totalCount + " captures"));

        if (items.isEmpty()) {
            if (pending == null || pending.isEmpty()) {
                tvEmpty.setVisibility(View.VISIBLE);
                return;
            }
        }
        tvEmpty.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        if (pending != null) {
            for (DatabaseHelper.PendingCaptureRow p : pending) {
                if (p == null) continue;
                container.addView(buildPendingCard(inflater, p));
            }
        }
        for (CaptureItem item : items) {
            container.addView(buildCard(inflater, item));
        }
    }

    private View buildPendingCard(LayoutInflater inflater, DatabaseHelper.PendingCaptureRow row) {
        View v = inflater.inflate(R.layout.item_capture_card, container, false);

        View cardThumb = v.findViewById(R.id.cardCaptureThumb);
        ImageView ivThumb = v.findViewById(R.id.ivCaptureThumb);
        TextView tvTitle = v.findViewById(R.id.tvCaptureCommonName);
        TextView tvSci = v.findViewById(R.id.tvCaptureScientificName);
        TextView tvDesc = v.findViewById(R.id.tvCaptureDescription);
        TextView tvRecorded = v.findViewById(R.id.tvCaptureRecordedAt);
        TextView tvSync = v.findViewById(R.id.tvCaptureSyncStatus);
        TextView tvSyncErr = v.findViewById(R.id.tvCaptureSyncError);
        TextView tvLoc = v.findViewById(R.id.tvCaptureLocation);
        TextView tvNotes = v.findViewById(R.id.tvCaptureNotes);
        MaterialButton btnRetry = v.findViewById(R.id.btnRetryCaptureSync);
        MaterialButton btnEdit = v.findViewById(R.id.btnEditCapture);
        MaterialButton btnDelete = v.findViewById(R.id.btnDeleteCapture);

        if (tvTitle != null) tvTitle.setText(row.commonName);
        if (tvSci != null) {
            tvSci.setText(row.scientificName);
            tvSci.setVisibility(TextUtils.isEmpty(row.scientificName) ? View.GONE : View.VISIBLE);
        }
        if (tvDesc != null) {
            tvDesc.setText(row.description);
            tvDesc.setVisibility(TextUtils.isEmpty(row.description) ? View.GONE : View.VISIBLE);
        }

        if (tvRecorded != null) {
            long when = row.observedAt > 0 ? row.observedAt : row.createdAt;
            tvRecorded.setText(ObservationPicker.formatDateTime(Locale.getDefault(), when));
            tvRecorded.setVisibility(View.VISIBLE);
        }

        if (tvSync != null) {
            if (row.syncState == DatabaseHelper.CAPTURE_SYNC_UPLOADING) {
                tvSync.setText("Uploading…");
                tvSync.setTextColor(0xFF607066);
            } else if (row.syncState == DatabaseHelper.CAPTURE_SYNC_FAILED) {
                String detail = row.lastError != null ? row.lastError.trim() : "";
                if (detail.toLowerCase(Locale.getDefault()).contains("photo")) {
                    tvSync.setText("Saved, photo upload failed");
                    tvSync.setTextColor(0xFFD8584B);
                } else {
                    tvSync.setText("Sync failed (will retry)");
                    tvSync.setTextColor(0xFFD8584B);
                }
            } else {
                tvSync.setText("Saved offline (waiting for sync)");
                tvSync.setTextColor(0xFF607066);
            }
            tvSync.setVisibility(View.VISIBLE);
        }

        if (tvSyncErr != null) {
            if (row.syncState == DatabaseHelper.CAPTURE_SYNC_FAILED) {
                String detail = row.lastError != null ? row.lastError.trim() : "";
                if (!TextUtils.isEmpty(detail)) {
                    if (detail.toLowerCase(Locale.getDefault()).contains("photo")) {
                        tvSyncErr.setText("Photo upload failed. You can tap Retry sync when you have internet.");
                    } else {
                        tvSyncErr.setText(detail);
                    }
                } else {
                    tvSyncErr.setText("Could not sync. Check internet connection or sign-in.");
                }
                tvSyncErr.setVisibility(View.VISIBLE);
            } else {
                tvSyncErr.setVisibility(View.GONE);
            }
        }

        if (tvLoc != null) {
            if (row.latitude != null && row.longitude != null) {
                tvLoc.setText(String.format(Locale.getDefault(),
                        "Lat %.5f · Lng %.5f", row.latitude, row.longitude));
                tvLoc.setVisibility(View.VISIBLE);
            } else {
                tvLoc.setVisibility(View.GONE);
            }
        }

        if (tvNotes != null) {
            if (!TextUtils.isEmpty(row.notes)) {
                tvNotes.setText(row.notes);
                tvNotes.setVisibility(View.VISIBLE);
            } else {
                tvNotes.setVisibility(View.GONE);
            }
        }

        if (ivThumb != null) {
            String path = row.photoPath;
            if (!TextUtils.isEmpty(path)) {
                if (cardThumb != null) cardThumb.setVisibility(View.VISIBLE);
                ivThumb.setVisibility(View.VISIBLE);
                Glide.with(v).load(path).centerCrop().into(ivThumb);
                View.OnClickListener open = vv -> PhotoViewer.show(this, path);
                ivThumb.setOnClickListener(open);
                if (cardThumb != null) cardThumb.setOnClickListener(open);
            } else {
                if (cardThumb != null) cardThumb.setVisibility(View.GONE);
                ivThumb.setVisibility(View.GONE);
            }
        }

        // Edit updates SQLite only; cloud sync runs via OfflineCapturesRepository (same docId).
        if (btnEdit != null) {
            if (row.syncState == DatabaseHelper.CAPTURE_SYNC_UPLOADING) {
                btnEdit.setVisibility(View.GONE);
            } else {
                btnEdit.setVisibility(View.VISIBLE);
                btnEdit.setOnClickListener(view ->
                        new PendingCaptureEditDialog(MyCapturesActivity.this, MyCapturesActivity.this::load).show(row));
            }
        }
        if (btnRetry != null) {
            btnRetry.setVisibility(row.syncState == DatabaseHelper.CAPTURE_SYNC_UPLOADING ? View.GONE : View.VISIBLE);
            btnRetry.setOnClickListener(view -> {
                try {
                    new DatabaseHelper(MyCapturesActivity.this).resetPendingCaptureForRetry(row.localId);
                    OfflineCapturesRepository.syncBestEffort(getApplicationContext());
                    Toast.makeText(MyCapturesActivity.this, "Retrying sync…", Toast.LENGTH_SHORT).show();
                    load();
                } catch (Exception e) {
                    Toast.makeText(MyCapturesActivity.this, "Could not retry.", Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (btnDelete != null) {
            btnDelete.setOnClickListener(view -> {
                try { new DatabaseHelper(this).deletePendingCapture(row.localId); } catch (Exception ignored) {}
                Toast.makeText(this, "Removed offline capture.", Toast.LENGTH_SHORT).show();
                load();
            });
        }

        return v;
    }

    private View buildCard(LayoutInflater inflater, CaptureItem item) {
        View v = inflater.inflate(R.layout.item_capture_card, container, false);

        View cardThumb = v.findViewById(R.id.cardCaptureThumb);
        ImageView ivThumb = v.findViewById(R.id.ivCaptureThumb);
        TextView tvTitle = v.findViewById(R.id.tvCaptureCommonName);
        TextView tvSci = v.findViewById(R.id.tvCaptureScientificName);
        TextView tvDesc = v.findViewById(R.id.tvCaptureDescription);
        TextView tvRecorded = v.findViewById(R.id.tvCaptureRecordedAt);
        TextView tvSync = v.findViewById(R.id.tvCaptureSyncStatus);
        TextView tvSyncErr = v.findViewById(R.id.tvCaptureSyncError);
        TextView tvLoc = v.findViewById(R.id.tvCaptureLocation);
        TextView tvNotes = v.findViewById(R.id.tvCaptureNotes);

        MaterialButton btnRetry = v.findViewById(R.id.btnRetryCaptureSync);
        MaterialButton btnEdit = v.findViewById(R.id.btnEditCapture);
        MaterialButton btnDelete = v.findViewById(R.id.btnDeleteCapture);
        if (btnRetry != null) btnRetry.setVisibility(View.GONE);
        if (tvSyncErr != null) tvSyncErr.setVisibility(View.GONE);

        String displayCommon = resolveDisplayName(item);
        String displaySci = resolveScientificName(item);
        String displayDesc = resolveDescription(item);

        if (ivThumb != null) {
            String url = item != null ? item.getPhotoUrl() : "";
            if (!TextUtils.isEmpty(url)) {
                if (cardThumb != null) cardThumb.setVisibility(View.VISIBLE);
                ivThumb.setVisibility(View.VISIBLE);
                Glide.with(v).load(url).centerCrop().into(ivThumb);
                View.OnClickListener open = vv -> PhotoViewer.show(this, url);
                ivThumb.setOnClickListener(open);
                if (cardThumb != null) cardThumb.setOnClickListener(open);
            } else {
                if (cardThumb != null) cardThumb.setVisibility(View.GONE);
                ivThumb.setVisibility(View.GONE);
            }
        }

        if (tvTitle != null) tvTitle.setText(displayCommon);
        if (tvSci != null) {
            tvSci.setText(displaySci);
            tvSci.setVisibility(TextUtils.isEmpty(displaySci) ? View.GONE : View.VISIBLE);
        }
        if (tvDesc != null) {
            tvDesc.setText(displayDesc);
            tvDesc.setVisibility(TextUtils.isEmpty(displayDesc) ? View.GONE : View.VISIBLE);
        }

        if (tvRecorded != null) {
            long when = ObservationPicker.displayMillis(item.getObservedAt(), item.getCreatedAt(), item.getUpdatedAt());
            if (when > 0) {
                tvRecorded.setText(ObservationPicker.formatDateTime(Locale.getDefault(), when));
                tvRecorded.setVisibility(View.VISIBLE);
            } else {
                tvRecorded.setVisibility(View.GONE);
            }
        }

        if (tvSync != null) {
            tvSync.setText("Synced");
            tvSync.setTextColor(0xFF1F6B4F);
            tvSync.setVisibility(View.VISIBLE);
        }
        if (tvLoc != null) {
            if (item.getLatitude() != null && item.getLongitude() != null) {
                tvLoc.setText(String.format(Locale.getDefault(),
                        "Lat %.5f · Lng %.5f", item.getLatitude(), item.getLongitude()));
                tvLoc.setVisibility(View.VISIBLE);
            } else {
                tvLoc.setVisibility(View.GONE);
            }
        }
        if (tvNotes != null) {
            String n = item.getNotes();
            if (!TextUtils.isEmpty(n)) {
                tvNotes.setText(n);
                tvNotes.setVisibility(View.VISIBLE);
            } else {
                tvNotes.setVisibility(View.GONE);
            }
        }

        if (btnEdit != null) {
            btnEdit.setOnClickListener(view -> {
                new UserCaptureEditDialog(this, this::load).show(item);
            });
        }

        if (btnDelete != null) {
            btnDelete.setOnClickListener(view -> {
                CapturesRepository.delete(item.getId(), new CapturesRepository.OpCallback() {
                    @Override
                    public void onSuccess() {
                        runOnUiThread(() -> {
                            try { CaptureSyncStatusStore.clear(MyCapturesActivity.this, item.getId()); } catch (Exception ignored) {}
                            Toast.makeText(MyCapturesActivity.this, "Deleted.", Toast.LENGTH_SHORT).show();
                            load();
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() ->
                                Toast.makeText(MyCapturesActivity.this,
                                        TextUtils.isEmpty(message) ? "Delete failed." : message,
                                        Toast.LENGTH_SHORT).show());
                    }
                });
            });
        }

        return v;
    }

    private String resolveDisplayName(CaptureItem item) {
        if (item == null) return "";
        String key = item.getSpeciesKey();
        if (!TextUtils.isEmpty(key)) {
            JSONObject o = SpeciesOverridesCache.getOverride(this, key);
            if (o != null) {
                String common = o.optString("commonName", "");
                if (!TextUtils.isEmpty(common)) return common;
            }
        }
        return item.getCommonName();
    }

    private String resolveScientificName(CaptureItem item) {
        if (item == null) return "";
        String key = item.getSpeciesKey();
        if (!TextUtils.isEmpty(key)) {
            JSONObject o = SpeciesOverridesCache.getOverride(this, key);
            if (o != null) {
                String sci = o.optString("scientificName", "");
                if (!TextUtils.isEmpty(sci)) return sci;
            }
        }
        return item.getScientificName();
    }

    private String resolveDescription(CaptureItem item) {
        if (item == null) return "";
        String key = item.getSpeciesKey();
        if (!TextUtils.isEmpty(key)) {
            JSONObject o = SpeciesOverridesCache.getOverride(this, key);
            if (o != null) {
                String desc = o.optString("description", "");
                if (!TextUtils.isEmpty(desc)) return desc;
            }
        }
        return item.getDescription();
    }
}

