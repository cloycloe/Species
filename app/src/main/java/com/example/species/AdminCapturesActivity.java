package com.example.species;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.button.MaterialButton;
import com.bumptech.glide.Glide;

import java.util.List;
import java.util.Locale;

public class AdminCapturesActivity extends AppCompatActivity {
    private SessionManager sessionManager;
    private SpeciesCatalog catalog;

    private TextView tvCount;
    private TextView tvEmpty;
    private MaterialButton btnRetry;
    private LinearLayout container;
    private SwipeRefreshLayout swipeRefresh;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_captures);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        sessionManager = new SessionManager(this);
        if (!sessionManager.isSpeciesManager()) {
            finish();
            return;
        }

        AdminBottomNavHelper.setup(this, R.id.nav_admin_captures);
        catalog = new SpeciesCatalog(this);

        findViewById(R.id.btnBackAdminCaptures).setOnClickListener(v -> finish());

        tvCount = findViewById(R.id.tvAdminCapturesCount);
        tvEmpty = findViewById(R.id.tvEmptyAdminCaptures);
        btnRetry = findViewById(R.id.btnRetryAdminCaptures);
        container = findViewById(R.id.containerAdminCaptures);
        swipeRefresh = findViewById(R.id.swipeRefreshAdminCaptures);

        if (btnRetry != null) {
            btnRetry.setOnClickListener(v -> loadCaptures());
        }

        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(this::loadCaptures);
        }

        loadCaptures();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sessionManager.isSpeciesManager()) {
            finish();
            return;
        }
        loadCaptures();
    }

    private void loadCaptures() {
        if (swipeRefresh != null) swipeRefresh.setRefreshing(true);
        if (tvEmpty != null) tvEmpty.setVisibility(View.GONE);
        if (btnRetry != null) btnRetry.setVisibility(View.GONE);
        CapturesRepository.listAll(new CapturesRepository.ListCallback() {
            @Override
            public void onSuccess(List<CaptureItem> items) {
                runOnUiThread(() -> {
                    bind(items);
                    if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    String m = TextUtils.isEmpty(message) ? "Failed to load captures." : message;
                    Toast.makeText(AdminCapturesActivity.this, m, Toast.LENGTH_SHORT).show();
                    bind(java.util.Collections.emptyList());
                    if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                    if (tvEmpty != null) {
                        tvEmpty.setText("Unable to load captured species.\n" + m);
                        tvEmpty.setVisibility(View.VISIBLE);
                    }
                    if (btnRetry != null) btnRetry.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void bind(List<CaptureItem> items) {
        if (container == null) return;
        container.removeAllViews();

        if (tvCount != null) {
            tvCount.setText(String.format(Locale.getDefault(), "%d captures", items.size()));
        }

        if (items.isEmpty()) {
            if (tvEmpty != null) {
                if (TextUtils.isEmpty(tvEmpty.getText())) {
                    tvEmpty.setText("No captured species yet.");
                }
                tvEmpty.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (tvEmpty != null) tvEmpty.setVisibility(View.GONE);

        for (CaptureItem c : items) {
            container.addView(buildCard(c));
        }
    }

    private View buildCard(CaptureItem c) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_capture_card, container, false);

        View cardThumb = v.findViewById(R.id.cardCaptureThumb);
        ImageView ivThumb = v.findViewById(R.id.ivCaptureThumb);
        TextView tvOwner = v.findViewById(R.id.tvCaptureOwner);
        TextView tvTitle = v.findViewById(R.id.tvCaptureCommonName);
        TextView tvSci = v.findViewById(R.id.tvCaptureScientificName);
        TextView tvDesc = v.findViewById(R.id.tvCaptureDescription);
        TextView tvRecorded = v.findViewById(R.id.tvCaptureRecordedAt);
        TextView tvLoc = v.findViewById(R.id.tvCaptureLocation);
        TextView tvNotes = v.findViewById(R.id.tvCaptureNotes);

        MaterialButton btnRetry = v.findViewById(R.id.btnRetryCaptureSync);
        MaterialButton btnEdit = v.findViewById(R.id.btnEditCapture);
        MaterialButton btnDelete = v.findViewById(R.id.btnDeleteCapture);
        if (btnRetry != null) btnRetry.setVisibility(View.GONE);

        String displayName = resolveDisplayName(c);
        String sciName = resolveScientificName(c);
        String desc = resolveDescription(c);

        if (tvOwner != null) {
            String name = c != null ? c.getOwnerName() : "";
            String email = c != null ? c.getOwnerEmail() : "";
            String who = !TextUtils.isEmpty(name) ? name : email;
            if (!TextUtils.isEmpty(who)) {
                tvOwner.setText("Submitted by " + who);
                tvOwner.setVisibility(View.VISIBLE);
            } else {
                tvOwner.setVisibility(View.GONE);
            }
        }

        if (ivThumb != null) {
            String url = c != null ? c.getPhotoUrl() : "";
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

        if (tvTitle != null) tvTitle.setText(displayName);
        if (tvSci != null) {
            tvSci.setText(sciName);
            tvSci.setVisibility(TextUtils.isEmpty(sciName) ? View.GONE : View.VISIBLE);
        }
        if (tvDesc != null) {
            tvDesc.setText(desc);
            tvDesc.setVisibility(TextUtils.isEmpty(desc) ? View.GONE : View.VISIBLE);
        }

        if (tvRecorded != null) {
            long when = ObservationPicker.displayMillis(c.getObservedAt(), c.getCreatedAt(), c.getUpdatedAt());
            if (when > 0) {
                tvRecorded.setText(ObservationPicker.formatDateTime(Locale.getDefault(), when));
                tvRecorded.setVisibility(View.VISIBLE);
            } else {
                tvRecorded.setVisibility(View.GONE);
            }
        }
        if (tvLoc != null) {
            if (c.getLatitude() != null && c.getLongitude() != null) {
                tvLoc.setText(String.format(Locale.getDefault(),
                        "Lat %.5f · Lng %.5f", c.getLatitude(), c.getLongitude()));
                tvLoc.setVisibility(View.VISIBLE);
            } else {
                tvLoc.setVisibility(View.GONE);
            }
        }
        if (tvNotes != null) {
            if (!TextUtils.isEmpty(c.getNotes())) {
                tvNotes.setText(c.getNotes());
                tvNotes.setVisibility(View.VISIBLE);
            } else {
                tvNotes.setVisibility(View.GONE);
            }
        }

        if (btnEdit != null) btnEdit.setOnClickListener(vv -> new AdminCaptureEditDialog(this, this::loadCaptures).show(c));
        if (btnDelete != null) btnDelete.setOnClickListener(vv -> confirmDelete(c));

        return v;
    }

    private String resolveSpeciesKey(CaptureItem c) {
        if (c.getSpeciesKey() != null && !c.getSpeciesKey().trim().isEmpty()) {
            return c.getSpeciesKey().trim();
        }
        if (catalog == null) return "";
        return catalog.resolveKeyFromScanLabel(c.getCommonName());
    }

    private String resolveDisplayName(CaptureItem c) {
        String key = resolveSpeciesKey(c);
        if (catalog != null && key != null && !key.isEmpty()) {
            String dn = catalog.getDisplayName(key);
            if (dn != null && !dn.trim().isEmpty()) return dn.trim();
        }
        String cn = c.getCommonName() == null ? "" : c.getCommonName().trim();
        return cn.isEmpty() ? "Captured species" : cn;
    }

    private String resolveScientificName(CaptureItem c) {
        String sci = c.getScientificName() == null ? "" : c.getScientificName().trim();
        if (!sci.isEmpty()) return sci;
        try {
            String key = resolveSpeciesKey(c);
            org.json.JSONObject o = SpeciesOverridesCache.getOverride(this, key);
            if (o != null) {
                String s = o.optString("scientificName", "").trim();
                if (!s.isEmpty()) return s;
            }
        } catch (Exception ignored) {}
        return "";
    }

    private String resolveDescription(CaptureItem c) {
        String d = c.getDescription() == null ? "" : c.getDescription().trim();
        if (!d.isEmpty()) return d;
        try {
            String key = resolveSpeciesKey(c);
            org.json.JSONObject o = SpeciesOverridesCache.getOverride(this, key);
            if (o != null) {
                String s = o.optString("description", "").trim();
                if (!s.isEmpty()) return s;
            }
        } catch (Exception ignored) {}
        return "";
    }

    private void confirmDelete(CaptureItem c) {
        new AlertDialog.Builder(this)
                .setTitle("Delete capture?")
                .setMessage("This will permanently delete this capture.")
                .setPositiveButton("Delete", (d, w) -> CapturesRepository.delete(c.getId(), new CapturesRepository.OpCallback() {
                    @Override public void onSuccess() { runOnUiThread(() -> { Toast.makeText(AdminCapturesActivity.this, "Deleted.", Toast.LENGTH_SHORT).show(); loadCaptures(); }); }
                    @Override public void onError(String message) { runOnUiThread(() -> Toast.makeText(AdminCapturesActivity.this, message, Toast.LENGTH_SHORT).show()); }
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}

