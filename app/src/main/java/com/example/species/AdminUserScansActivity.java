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
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class AdminUserScansActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private SwipeRefreshLayout swipeRefresh;
    private TextView tvCount;
    private TextView tvEmpty;
    private MaterialButton btnRetry;
    private LinearLayout container;

    private final Map<String, String> uidToNameCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_user_scans);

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

        AdminBottomNavHelper.setup(this, R.id.nav_admin_scans);

        swipeRefresh = findViewById(R.id.swipeRefreshAdminUserScans);
        tvCount = findViewById(R.id.tvAdminUserScansCount);
        tvEmpty = findViewById(R.id.tvEmptyAdminUserScans);
        btnRetry = findViewById(R.id.btnRetryAdminUserScans);
        container = findViewById(R.id.containerAdminUserScans);

        findViewById(R.id.btnBackAdminUserScans).setOnClickListener(v -> finish());

        if (btnRetry != null) btnRetry.setOnClickListener(v -> load());
        if (swipeRefresh != null) {
            swipeRefresh.setColorSchemeResources(R.color.green_primary, R.color.accent_warm);
            swipeRefresh.setOnRefreshListener(this::load);
        }

        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sessionManager.isSpeciesManager()) {
            finish();
            return;
        }
        load();
    }

    private void load() {
        if (swipeRefresh != null) swipeRefresh.setRefreshing(true);
        if (tvEmpty != null) tvEmpty.setVisibility(View.GONE);
        if (btnRetry != null) btnRetry.setVisibility(View.GONE);

        if (!NetworkAvailability.isOnline(this) || !FirebaseAvailability.isConfigured(this)) {
            showError("Internet + Firebase are required to view synced scans.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("all_scans")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(500)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<DocumentSnapshot> docs = new ArrayList<>();
                    for (DocumentSnapshot d : snapshot.getDocuments()) {
                        if (d == null) continue;
                        // Tombstones / soft-deleted scans must not reappear for admins.
                        if (Boolean.TRUE.equals(d.getBoolean("deleted"))) continue;
                        docs.add(d);
                    }
                    Set<String> uids = new HashSet<>();
                    for (DocumentSnapshot d : docs) {
                        String uid = safe(d.getString("ownerUid"));
                        if (!TextUtils.isEmpty(uid)) uids.add(uid);
                    }
                    fetchNamesBestEffort(new ArrayList<>(uids), () -> bind(docs));
                })
                .addOnFailureListener(e -> showError(e != null && e.getLocalizedMessage() != null
                        ? e.getLocalizedMessage()
                        : "Failed to load scans."));
    }

    private void fetchNamesBestEffort(List<String> uids, Runnable done) {
        if (uids == null || uids.isEmpty()) {
            done.run();
            return;
        }
        // Simple cache fill: fetch each missing uid once.
        final int[] remaining = {0};
        for (String uid : uids) {
            if (TextUtils.isEmpty(uid) || uidToNameCache.containsKey(uid)) continue;
            remaining[0]++;
            FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(uid)
                    .get()
                    .addOnSuccessListener(doc -> {
                        String name = doc != null ? doc.getString("fullName") : "";
                        if (TextUtils.isEmpty(name)) name = "";
                        uidToNameCache.put(uid, name);
                        remaining[0]--;
                        if (remaining[0] <= 0) done.run();
                    })
                    .addOnFailureListener(err -> {
                        uidToNameCache.put(uid, "");
                        remaining[0]--;
                        if (remaining[0] <= 0) done.run();
                    });
        }
        if (remaining[0] == 0) done.run();
    }

    private void bind(List<DocumentSnapshot> docs) {
        runOnUiThread(() -> {
            if (container != null) container.removeAllViews();
            int count = docs != null ? docs.size() : 0;
            if (tvCount != null) tvCount.setText(String.format(Locale.getDefault(), "%d scans", count));

            if (docs == null || docs.isEmpty()) {
                if (tvEmpty != null) {
                    tvEmpty.setText("No synced scans yet.\nUsers must be online to sync scan photos.");
                    tvEmpty.setVisibility(View.VISIBLE);
                }
                if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
                return;
            }

            LayoutInflater inflater = LayoutInflater.from(this);
            for (DocumentSnapshot d : docs) {
                container.addView(buildCard(inflater, d));
            }
            if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
        });
    }

    private View buildCard(LayoutInflater inflater, DocumentSnapshot d) {
        View v = inflater.inflate(R.layout.item_admin_user_scan_card, container, false);
        ImageView iv = v.findViewById(R.id.ivAdminScanImage);
        TextView tvOwner = v.findViewById(R.id.tvAdminScanOwner);
        TextView tvSpecies = v.findViewById(R.id.tvAdminScanSpecies);
        TextView tvDate = v.findViewById(R.id.tvAdminScanDate);
        TextView tvNotes = v.findViewById(R.id.tvAdminScanNotes);

        String uid = extractUid(d);
        String ownerName = safe(d.getString("ownerName"));
        if (TextUtils.isEmpty(ownerName) && !TextUtils.isEmpty(uid)) {
            ownerName = safe(uidToNameCache.get(uid));
        }
        if (TextUtils.isEmpty(ownerName)) ownerName = safe(d.getString("ownerEmail"));
        if (TextUtils.isEmpty(ownerName)) ownerName = "Unknown user";
        if (tvOwner != null) tvOwner.setText(ownerName);

        String species = safe(d.getString("speciesName"));
        if (TextUtils.isEmpty(species)) species = "Unknown species";
        if (tvSpecies != null) tvSpecies.setText(species);

        String scanDate = safe(d.getString("scanDate"));
        if (tvDate != null) tvDate.setText(formatScanDate(scanDate));

        String notes = safe(d.getString("notes"));
        if (tvNotes != null) {
            tvNotes.setText(notes);
            tvNotes.setVisibility(TextUtils.isEmpty(notes) ? View.GONE : View.VISIBLE);
        }

        String photoUrl = safe(d.getString("photoUrl"));
        if (!TextUtils.isEmpty(photoUrl) && iv != null) {
            Glide.with(v).load(photoUrl).centerCrop().into(iv);
            iv.setOnClickListener(vv -> PhotoViewer.show(this, photoUrl));
        } else if (iv != null) {
            iv.setImageResource(R.drawable.hmslogo2);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        }

        return v;
    }

    private void showError(String message) {
        runOnUiThread(() -> {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            if (tvEmpty != null) {
                tvEmpty.setText(message);
                tvEmpty.setVisibility(View.VISIBLE);
            }
            if (btnRetry != null) btnRetry.setVisibility(View.VISIBLE);
            if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
        });
    }

    private String extractUid(DocumentSnapshot d) {
        try {
            return safe(d.getString("ownerUid"));
        } catch (Exception ignored) {
            return "";
        }
    }

    private String safe(String s) { return s == null ? "" : s.trim(); }

    private String formatScanDate(String millis) {
        try {
            long t = Long.parseLong(millis);
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MMM dd, yyyy HH:mm", java.util.Locale.getDefault());
            return "Scanned: " + sdf.format(new java.util.Date(t));
        } catch (Exception ignored) {
            return TextUtils.isEmpty(millis) ? "" : ("Scanned: " + millis);
        }
    }
}

