package com.example.species;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.GoogleMap.InfoWindowAdapter;
import com.google.maps.android.heatmaps.HeatmapTileProvider;
import com.google.maps.android.heatmaps.WeightedLatLng;
import com.google.maps.android.heatmaps.Gradient;
import com.google.android.gms.maps.model.TileOverlay;
import com.google.android.gms.maps.model.TileOverlayOptions;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Field scans from SQLite + BMS/PAMB historical points (SQLite, synced from Firestore).
 */
public class MapsFragment extends Fragment {

    /** When true, fragment lives inside a scrollable dashboard — host should wrap the map in {@link MapNestedScrollDisallowFrameLayout}. */
    public static final String ARG_EMBEDDED_IN_SCROLL = "embedded_in_scroll";

    private enum LayerMode {
        ALL,
        SCANS_ONLY,
        BMS_ONLY
    }

    private GoogleMap googleMap;
    private final Map<Marker, LocationBundle> bundlesByMarker = new java.util.HashMap<>();
    // InfoWindow images are rendered as a snapshot; we cache loaded bitmaps and refresh the window.
    private final android.util.LruCache<String, Bitmap> infoWindowBitmapCache =
            new android.util.LruCache<>(24);

    private List<ScanItem> allScans = new ArrayList<>();
    private List<BmsHistoricalRecord> allHistorical = new ArrayList<>();
    private List<CaptureItem> allCaptures = new ArrayList<>();
    private boolean isAdminMap = false;
    private SpeciesCatalog speciesCatalog;

    /** Scan heat intensity (original classic heatmap gradient). */
    private TileOverlay scanHeatmapOverlay;
    /** Capture heat intensity (warm/yellow tones) — only at capture-only locations (no scan at same spot). */
    private TileOverlay captureHeatmapOverlay;
    /** Historical heat intensity (green tones) — optional overlay for dense datasets. */
    private TileOverlay historicalHeatmapOverlay;
    private boolean heatmapVisible = false;

    // Maps filters (user-side): same spirit as Analytics historical filters.
    @Nullable private String filterSpeciesKey = null;
    @Nullable private String filterYear = null;
    @Nullable private String filterSemester = null;
    // Adviser update: historical pins should be visible by default.
    private boolean showHistoricalPins = true;
    private boolean showHeatmap = true;

    private static final int LOC_KEY_DECIMALS = 5; // ~1.1m precision; merges same-spot pins

    private static final class LocationBundle {
        final String key;
        final double lat;
        final double lng;
        final List<ScanItem> scans = new ArrayList<>();
        final List<BmsHistoricalRecord> historical = new ArrayList<>();
        final List<CaptureItem> captures = new ArrayList<>();

        LocationBundle(String key, double lat, double lng) {
            this.key = key;
            this.lat = lat;
            this.lng = lng;
        }

        boolean hasScans() { return !scans.isEmpty(); }
        boolean hasHistorical() { return !historical.isEmpty(); }
        boolean hasCaptures() { return !captures.isEmpty(); }

        String sourcesLabel() {
            List<String> parts = new ArrayList<>();
            if (hasScans()) parts.add("Scan");
            if (hasCaptures()) parts.add("Capture");
            if (hasHistorical()) parts.add("Historical");
            return android.text.TextUtils.join(" + ", parts);
        }
    }

    private final OnMapReadyCallback callback = new OnMapReadyCallback() {
        @Override
        public void onMapReady(GoogleMap map) {
            googleMap = map;
            DatabaseHelper dbHelper = new DatabaseHelper(getContext());
            allScans = dbHelper.getAllScans();
            allHistorical = HistoricalObservationsLoader.load(requireContext(), speciesCatalog);
            allCaptures = new ArrayList<>();

            boolean adminMap = false;
            try {
                adminMap = new SessionManager(requireContext()).isSpeciesManager();
            } catch (Exception ignored) {
            }
            isAdminMap = adminMap;

            // Offline-first: always include local pending captures for user maps.
            try { appendPendingCapturesIfUserMap(); } catch (Exception ignored) {}

            LatLng defaultLocation = new LatLng(6.7165, 126.1153);
            boolean hasLocations = false;
            for (ScanItem scan : allScans) {
                if (scan.getLatitude() != null && scan.getLongitude() != null) {
                    defaultLocation = new LatLng(scan.getLatitude(), scan.getLongitude());
                    hasLocations = true;
                    break;
                }
            }
            if (!hasLocations && !allHistorical.isEmpty()) {
                BmsHistoricalRecord first = allHistorical.get(0);
                defaultLocation = new LatLng(first.getLatitude(), first.getLongitude());
                hasLocations = true;
            }

            map.moveCamera(CameraUpdateFactory.newLatLngZoom(defaultLocation, hasLocations ? 12 : 11));

            Bundle fragArgs = getArguments();
            if (fragArgs != null && fragArgs.getBoolean(ARG_EMBEDDED_IN_SCROLL, false)) {
                map.getUiSettings().setScrollGesturesEnabled(true);
                map.getUiSettings().setZoomGesturesEnabled(true);
                map.getUiSettings().setRotateGesturesEnabled(true);
                map.getUiSettings().setTiltGesturesEnabled(true);
            }

            map.setInfoWindowAdapter(new CustomInfoWindowAdapter());
            map.getUiSettings().setZoomControlsEnabled(true);
            map.getUiSettings().setCompassEnabled(true);
            // Some devices/ROMs can throw SecurityException from Play Services when the
            // my-location button is enabled without a fully healthy GMS state.
            // The map still works fine without it.
            try {
                map.getUiSettings().setMyLocationButtonEnabled(false);
            } catch (SecurityException ignored) {
            }
            // If a merged pin has multiple sources, let the user choose which card to view.
            map.setOnMarkerClickListener(marker -> {
                try {
                    LocationBundle b = bundlesByMarker.get(marker);
                    if (b == null) return false;

                    int sources = (b.hasScans() ? 1 : 0) + (b.hasCaptures() ? 1 : 0) + (b.hasHistorical() ? 1 : 0);
                    if (sources <= 1) {
                        marker.setTag(null);
                        marker.showInfoWindow();
                        return true;
                    }

                    BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
                    View content = LayoutInflater.from(requireContext()).inflate(R.layout.sheet_view_pin_as, null, false);

                    View cardScan = content.findViewById(R.id.cardOptionScan);
                    View cardCapture = content.findViewById(R.id.cardOptionCapture);
                    View cardHistorical = content.findViewById(R.id.cardOptionHistorical);
                    View btnCancel = content.findViewById(R.id.btnSheetCancel);

                    if (cardScan != null) cardScan.setVisibility(b.hasScans() ? View.VISIBLE : View.GONE);
                    if (cardCapture != null) cardCapture.setVisibility(b.hasCaptures() ? View.VISIBLE : View.GONE);
                    if (cardHistorical != null) cardHistorical.setVisibility(b.hasHistorical() ? View.VISIBLE : View.GONE);

                    if (cardScan != null) {
                        cardScan.setOnClickListener(v -> {
                            marker.setTag("SCAN");
                            marker.showInfoWindow();
                            sheet.dismiss();
                        });
                    }
                    if (cardCapture != null) {
                        cardCapture.setOnClickListener(v -> {
                            marker.setTag("CAPTURE");
                            marker.showInfoWindow();
                            sheet.dismiss();
                        });
                    }
                    if (cardHistorical != null) {
                        cardHistorical.setOnClickListener(v -> {
                            marker.setTag("HISTORICAL");
                            marker.showInfoWindow();
                            sheet.dismiss();
                        });
                    }
                    if (btnCancel != null) btnCancel.setOnClickListener(v -> sheet.dismiss());

                    sheet.setContentView(content);
                    sheet.show();
                    return true;
                } catch (Exception ignored) {
                    return false;
                }
            });

            try {
                applyMapContent();
            } catch (Exception ignored) {
                // Never crash the app for map rendering issues.
                // The map can still be used even if some layers fail to render.
            }

            // Admin map should reflect all users' saved scans (Firestore denormalized collection),
            // not just the admin device's local SQLite scans.
            if (adminMap) {
                fetchAdminScansFromCloud();
            }

            // Pull the latest admin-published historical records in the background,
            // then refresh the map so the user sees new pins without restarting the app.
            HistoricalRecordsRepository.syncFromCloud(requireContext(),
                    new HistoricalRecordsRepository.SyncCallback() {
                        @Override public void onSuccess(int recordsSynced) {
                            if (!isAdded() || googleMap == null) return;
                            allHistorical = HistoricalObservationsLoader.load(requireContext(), speciesCatalog);
                            try {
                                applyMapContent();
                            } catch (Exception ignored) {
                            }
                        }
                        @Override public void onError(String message) {
                            // Silent: the user already sees cached data.
                        }
                    });

            // Pull captures: all users' field notes for admins; current user only for everyone else.
            try {
                if (FirebaseAvailability.isConfigured(requireContext())
                        && NetworkAvailability.isOnline(requireContext())
                        && com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null) {
                    CapturesRepository.ListCallback capCb = new CapturesRepository.ListCallback() {
                        @Override public void onSuccess(List<CaptureItem> items) {
                            if (!isAdded() || googleMap == null) return;
                            allCaptures = items != null ? items : new ArrayList<>();
                            // Keep local pending captures visible even after cloud load.
                            try { appendPendingCapturesIfUserMap(); } catch (Exception ignored) {}
                            // Preload thumbnails so info window photos appear quickly.
                            try {
                                for (CaptureItem c : allCaptures) {
                                    if (c == null) continue;
                                    String url = c.getPhotoUrl() != null ? c.getPhotoUrl().trim() : "";
                                    if (url.isEmpty()) continue;
                                    if (infoWindowBitmapCache.get(url) != null) continue;
                                    com.bumptech.glide.Glide.with(requireContext())
                                            .asBitmap()
                                            .load(url)
                                            .centerCrop()
                                            .into(new com.bumptech.glide.request.target.CustomTarget<Bitmap>(360, 360) {
                                                @Override
                                                public void onResourceReady(@NonNull Bitmap resource,
                                                                            @Nullable com.bumptech.glide.request.transition.Transition<? super Bitmap> transition) {
                                                    infoWindowBitmapCache.put(url, resource);
                                                }

                                                @Override
                                                public void onLoadCleared(@Nullable android.graphics.drawable.Drawable placeholder) {
                                                }
                                            });
                                }
                            } catch (Exception ignored) {
                            }
                            try {
                                applyMapContent();
                            } catch (Exception ignored) {
                            }
                        }

                        @Override public void onError(String message) {
                            // Silent: map still works with scans + historical.
                        }
                    };
                    if (adminMap) {
                        CapturesRepository.listAll(capCb);
                    } else {
                        String uid = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getUid();
                        CapturesRepository.listForUser(uid, capCb);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    };

    /**
     * For user maps only, append local offline captures (pending_captures) so users see their saved points
     * even with no signal. These are stored only on-device and should not appear in admin views.
     */
    private void appendPendingCapturesIfUserMap() {
        if (isAdminMap) return;
        if (!isAdded()) return;
        com.google.firebase.auth.FirebaseUser u = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;

        String uid = u.getUid();
        List<DatabaseHelper.PendingCaptureRow> pending =
                new DatabaseHelper(requireContext()).listPendingCapturesForUser(uid);
        if (pending == null || pending.isEmpty()) return;

        HashSet<String> existingIds = new HashSet<>();
        for (CaptureItem c : allCaptures) {
            if (c == null) continue;
            String id = c.getId();
            if (id != null && !id.trim().isEmpty()) existingIds.add(id.trim());
        }

        for (DatabaseHelper.PendingCaptureRow row : pending) {
            if (row == null) continue;
            if (row.latitude == null || row.longitude == null) continue;
            String docId = row.docId != null ? row.docId.trim() : "";
            if (!docId.isEmpty() && existingIds.contains(docId)) continue;

            String localNotes = row.notes != null ? row.notes : "";
            localNotes = localNotes.trim().isEmpty()
                    ? "[LOCAL — not synced yet]"
                    : ("[LOCAL — not synced yet]\n" + localNotes.trim());

            allCaptures.add(new CaptureItem(
                    !docId.isEmpty() ? docId : ("pending_" + row.localId),
                    uid,
                    "",
                    u.getEmail() != null ? u.getEmail() : "",
                    "",
                    row.photoPath != null ? row.photoPath : "",
                    row.commonName != null ? row.commonName : "",
                    row.scientificName != null ? row.scientificName : "",
                    row.description != null ? row.description : "",
                    row.latitude,
                    row.longitude,
                    localNotes,
                    null,
                    null,
                    row.timeOfArrival,
                    null,
                    row.modeOfObservation,
                    row.startTime,
                    row.endTime,
                    null,
                    null,
                    null,
                    null,
                    row.createdAt,
                    row.updatedAt,
                    row.observedAt
            ));
        }
    }

    private void fetchAdminScansFromCloud() {
        try {
            if (!isAdded() || googleMap == null) return;
            if (!FirebaseAvailability.isConfigured(requireContext())) return;
            if (!NetworkAvailability.isOnline(requireContext())) return;

            FirebaseFirestore.getInstance()
                    .collection("all_scans")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(700)
                    .get()
                    .addOnSuccessListener(snapshot -> {
                        if (!isAdded() || googleMap == null) return;
                        List<ScanItem> out = new ArrayList<>();
                        for (DocumentSnapshot d : snapshot.getDocuments()) {
                            if (d == null) continue;
                            if (Boolean.TRUE.equals(d.getBoolean("deleted"))) continue;
                            Double lat = d.getDouble("latitude");
                            Double lng = d.getDouble("longitude");
                            if (lat == null || lng == null) continue;

                            String species = d.getString("speciesName");
                            String scanDate = d.getString("scanDate");
                            String ownerName = d.getString("ownerName");
                            String ownerEmail = d.getString("ownerEmail");
                            String notes = d.getString("notes");
                            String photoUrl = d.getString("photoUrl");

                            String who = (ownerName != null && !ownerName.trim().isEmpty())
                                    ? ownerName.trim()
                                    : (ownerEmail != null ? ownerEmail.trim() : "");
                            String mergedNotes = "";
                            if (who != null && !who.trim().isEmpty()) {
                                mergedNotes = "By: " + who.trim();
                            }
                            if (notes != null && !notes.trim().isEmpty()) {
                                mergedNotes = mergedNotes.isEmpty() ? notes.trim() : (mergedNotes + "\n" + notes.trim());
                            }

                            int id = 0;
                            try {
                                id = d.getId() != null ? d.getId().hashCode() : 0;
                            } catch (Exception ignored) {
                            }
                            out.add(new ScanItem(
                                    id,
                                    (photoUrl != null && !photoUrl.trim().isEmpty()) ? photoUrl.trim() : "",
                                    (species != null && !species.trim().isEmpty()) ? species.trim() : "Unknown species",
                                    (scanDate != null && !scanDate.trim().isEmpty()) ? scanDate.trim() : String.valueOf(System.currentTimeMillis()),
                                    mergedNotes,
                                    lat,
                                    lng
                            ));
                        }

                        // Replace scan list for admin view.
                        allScans = out;
                        try { applyMapContent(); } catch (Exception ignored) {}
                    })
                    .addOnFailureListener(e -> {
                        // Silent fallback: admin still sees local scans (if any) + captures + historical.
                    });
        } catch (Exception ignored) {
        }
    }

    private void applyMapContent() {
        if (googleMap == null) {
            return;
        }
        try {
            clearAllMarkers();
        } catch (Exception ignored) {
        }

        // Scans are always shown and are NOT affected by the Historical filters.
        List<ScanItem> scansToPlot = filterScansForMap(LayerMode.ALL, null, null);
        List<BmsHistoricalRecord> historicalToPlot = filterHistoricalForMap(LayerMode.ALL, filterSpeciesKey, filterYear, filterSemester);
        List<CaptureItem> capturesToPlot = filterCapturesForMap(allCaptures);

        // One pin per location: bundle records by coordinate.
        List<LocationBundle> bundles = buildBundles(scansToPlot,
                showHistoricalPins ? historicalToPlot : new ArrayList<>(),
                capturesToPlot);
        try { addBundleMarkers(googleMap, bundles); } catch (Exception ignored) {}

        if (showHeatmap) {
            // Scans: classic heatmap. Historical: pins only (no green heat layer). Captures: yellow heat
            // only at capture-only coordinates (not merged with a scan at the same spot).
            try { addScanHeatmapLayer(googleMap, scansToPlot); } catch (Exception ignored) {}
            try { addCaptureHeatmapLayer(googleMap, capturesToPlot, scansToPlot); } catch (Exception ignored) {}
            try {
                if (showHistoricalPins) addHistoricalHeatmapLayer(googleMap, historicalToPlot);
                else removeHistoricalHeatmap();
            } catch (Exception ignored) {}
        } else {
            if (scanHeatmapOverlay != null) {
                scanHeatmapOverlay.remove();
                scanHeatmapOverlay = null;
            }
            if (captureHeatmapOverlay != null) {
                captureHeatmapOverlay.remove();
                captureHeatmapOverlay = null;
            }
            removeHistoricalHeatmap();
            heatmapVisible = false;
        }
    }

    private void removeHistoricalHeatmap() {
        if (historicalHeatmapOverlay != null) {
            historicalHeatmapOverlay.remove();
            historicalHeatmapOverlay = null;
        }
    }

    /** Green heat overlay for historical points (pins remain the primary UI). */
    private void addHistoricalHeatmapLayer(GoogleMap googleMap, List<BmsHistoricalRecord> historicalSubset) {
        List<LatLng> points = new ArrayList<>();
        if (historicalSubset != null) {
            for (BmsHistoricalRecord r : historicalSubset) {
                if (r == null) continue;
                points.add(new LatLng(r.getLatitude(), r.getLongitude()));
            }
        }

        removeHistoricalHeatmap();
        if (points.isEmpty()) return;

        int[] colors = {
                Color.TRANSPARENT,
                Color.argb(170, 76, 175, 80),   // brighter green
                Color.argb(235, 27, 145, 55)    // strong green core
        };
        float[] startPoints = {0.0f, 0.35f, 1.0f};
        Gradient gradient = new Gradient(colors, startPoints);

        HeatmapTileProvider provider = new HeatmapTileProvider.Builder()
                .data(points)
                .gradient(gradient)
                .radius(38)
                .opacity(0.72f)
                .build();

        historicalHeatmapOverlay = googleMap.addTileOverlay(new TileOverlayOptions().tileProvider(provider));
        heatmapVisible = true;
    }

    /** Original scan heatmap look (the one that was working earlier). */
    private void addScanHeatmapLayer(GoogleMap googleMap, List<ScanItem> scansSubset) {
        List<LatLng> points = new ArrayList<>();
        if (scansSubset != null) {
            for (ScanItem scan : scansSubset) {
                if (scan == null) continue;
                if (scan.getLatitude() != null && scan.getLongitude() != null) {
                    points.add(new LatLng(scan.getLatitude(), scan.getLongitude()));
                }
            }
        }

        if (scanHeatmapOverlay != null) {
            scanHeatmapOverlay.remove();
            scanHeatmapOverlay = null;
        }
        if (points.isEmpty()) return;

        int[] colors = {
                Color.TRANSPARENT,
                Color.rgb(0, 255, 0),
                Color.rgb(255, 255, 0),
                Color.rgb(255, 165, 0),
                Color.rgb(255, 0, 0)
        };
        float[] startPoints = {0.0f, 0.3f, 0.5f, 0.7f, 1.0f};
        Gradient gradient = new Gradient(colors, startPoints);

        // Builder default radius is 20px (maps-utils requires 10–50 inclusive). Avoid hard-coding
        // 50 in case of OEM/library quirks that reported "Radius not within bounds."
        HeatmapTileProvider provider = new HeatmapTileProvider.Builder()
                .data(points)
                .gradient(gradient)
                .opacity(0.6f)
                .build();

        scanHeatmapOverlay = googleMap.addTileOverlay(new TileOverlayOptions().tileProvider(provider));
        heatmapVisible = true;
    }

    /**
     * Capture heatmap: warm/yellow. Skips coordinates that also have a saved scan so merged red pins
     * keep the classic scan heat only (no stacked yellow layer changing the look).
     */
    private void addCaptureHeatmapLayer(GoogleMap googleMap,
                                        List<CaptureItem> capturesSubset,
                                        List<ScanItem> scansSubset) {
        java.util.Set<String> scanLocationKeys = new java.util.HashSet<>();
        if (scansSubset != null) {
            for (ScanItem s : scansSubset) {
                if (s == null || s.getLatitude() == null || s.getLongitude() == null) continue;
                scanLocationKeys.add(locationKey(s.getLatitude(), s.getLongitude()));
            }
        }

        List<LatLng> points = new ArrayList<>();
        if (capturesSubset != null) {
            for (CaptureItem c : capturesSubset) {
                if (c == null || c.getLatitude() == null || c.getLongitude() == null) continue;
                String k = locationKey(c.getLatitude(), c.getLongitude());
                if (scanLocationKeys.contains(k)) continue;
                points.add(new LatLng(c.getLatitude(), c.getLongitude()));
            }
        }

        if (captureHeatmapOverlay != null) {
            captureHeatmapOverlay.remove();
            captureHeatmapOverlay = null;
        }
        if (points.isEmpty()) return;

        int[] colors = {
                Color.argb(0, 255, 255, 255),
                Color.argb(150, 255, 235, 59),
                Color.argb(215, 255, 152, 0),
                Color.argb(235, 255, 111, 0)
        };
        float[] startPoints = {0.0f, 0.4f, 0.7f, 1.0f};
        Gradient gradient = new Gradient(colors, startPoints);

        HeatmapTileProvider provider = new HeatmapTileProvider.Builder()
                .data(points)
                .gradient(gradient)
                .opacity(0.6f)
                .build();

        captureHeatmapOverlay = googleMap.addTileOverlay(new TileOverlayOptions().tileProvider(provider));
        heatmapVisible = true;
    }

    private List<ScanItem> filterScansForMap(LayerMode layer, @Nullable String speciesKey, @Nullable String year) {
        List<ScanItem> out = new ArrayList<>();
        if (layer == LayerMode.BMS_ONLY) {
            return out;
        }
        for (ScanItem scan : allScans) {
            if (scan.getLatitude() == null || scan.getLongitude() == null) {
                continue;
            }
            if (speciesKey != null && speciesCatalog != null) {
                String resolved = speciesCatalog.resolveKeyFromScanLabel(scan.getSpeciesName());
                if (!speciesKey.equals(resolved)) {
                    continue;
                }
            }
            if (year != null) {
                if (!year.equals(extractYearFromMillis(scan.getScanDate()))) {
                    continue;
                }
            }
            out.add(scan);
        }
        return out;
    }

    private List<BmsHistoricalRecord> filterHistoricalForMap(
            LayerMode layer,
            @Nullable String speciesKey,
            @Nullable String year,
            @Nullable String semester
    ) {
        List<BmsHistoricalRecord> out = new ArrayList<>();
        if (layer == LayerMode.SCANS_ONLY) {
            return out;
        }
        for (BmsHistoricalRecord r : allHistorical) {
            if (r == null) continue;
            String rSpecies = r.getSpeciesKey() != null ? r.getSpeciesKey().trim().toLowerCase() : "";
            if (speciesKey != null && !speciesKey.trim().toLowerCase().equals(rSpecies)) {
                continue;
            }
            if (year != null) {
                if (r.getYear() == null || !year.equals(r.getYear().trim())) {
                    continue;
                }
            } else {
                if (r.getYear() != null) {
                    try {
                        int y = Integer.parseInt(r.getYear().trim());
                        if (y < 2023) {
                            continue;
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            if (semester != null) {
                String sem = r.getSemester() != null ? r.getSemester().trim() : "";
                if (!semester.equalsIgnoreCase(sem)) {
                    continue;
                }
            }
            out.add(r);
        }
        return out;
    }

    private List<CaptureItem> filterCapturesForMap(@Nullable List<CaptureItem> captures) {
        List<CaptureItem> out = new ArrayList<>();
        if (captures == null) return out;
        for (CaptureItem c : captures) {
            if (c == null) continue;
            if (c.getLatitude() == null || c.getLongitude() == null) continue;
            out.add(c);
        }
        return out;
    }

    private void clearAllMarkers() {
        for (Marker m : new ArrayList<>(bundlesByMarker.keySet())) {
            m.remove();
        }
        bundlesByMarker.clear();
    }

    private List<LocationBundle> buildBundles(List<ScanItem> scans,
                                              List<BmsHistoricalRecord> historical,
                                              List<CaptureItem> captures) {
        java.util.LinkedHashMap<String, LocationBundle> map = new java.util.LinkedHashMap<>();

        for (ScanItem s : scans) {
            if (s == null || s.getLatitude() == null || s.getLongitude() == null) continue;
            String k = locationKey(s.getLatitude(), s.getLongitude());
            LocationBundle b = map.get(k);
            if (b == null) {
                b = new LocationBundle(k, s.getLatitude(), s.getLongitude());
                map.put(k, b);
            }
            b.scans.add(s);
        }
        for (BmsHistoricalRecord r : historical) {
            if (r == null) continue;
            String k = locationKey(r.getLatitude(), r.getLongitude());
            LocationBundle b = map.get(k);
            if (b == null) {
                b = new LocationBundle(k, r.getLatitude(), r.getLongitude());
                map.put(k, b);
            }
            b.historical.add(r);
        }
        for (CaptureItem c : captures) {
            if (c == null || c.getLatitude() == null || c.getLongitude() == null) continue;
            String k = locationKey(c.getLatitude(), c.getLongitude());
            LocationBundle b = map.get(k);
            if (b == null) {
                b = new LocationBundle(k, c.getLatitude(), c.getLongitude());
                map.put(k, b);
            }
            b.captures.add(c);
        }
        return new ArrayList<>(map.values());
    }

    private String locationKey(double lat, double lng) {
        double scale = Math.pow(10, LOC_KEY_DECIMALS);
        double rLat = Math.round(lat * scale) / scale;
        double rLng = Math.round(lng * scale) / scale;
        return rLat + "," + rLng;
    }

    private void addBundleMarkers(GoogleMap map, List<LocationBundle> bundles) {
        for (LocationBundle b : bundles) {
            LatLng pos = new LatLng(b.lat, b.lng);
            String title = resolveBundleTitle(b);
            float hue = b.hasScans()
                    ? BitmapDescriptorFactory.HUE_RED
                    : (b.hasCaptures() ? BitmapDescriptorFactory.HUE_YELLOW : BitmapDescriptorFactory.HUE_GREEN);

            MarkerOptions options = new MarkerOptions()
                    .position(pos)
                    .title(title)
                    .icon(BitmapDescriptorFactory.defaultMarker(hue));

            Marker marker = map.addMarker(options);
            if (marker != null) {
                bundlesByMarker.put(marker, b);
            }
        }
    }

    private String resolveBundleTitle(LocationBundle b) {
        // Prefer showing a species name when possible.
        if (b.hasScans()) {
            ScanItem s = b.scans.get(0);
            String name = s != null ? s.getSpeciesName() : "";
            return (name != null && !name.trim().isEmpty()) ? name.trim() : "Scanned species";
        }
        if (b.hasCaptures()) {
            CaptureItem c = b.captures.get(0);
            String name = c != null ? c.getCommonName() : "";
            return (name != null && !name.trim().isEmpty()) ? name.trim() : "Captured species";
        }
        if (b.hasHistorical()) {
            BmsHistoricalRecord r = b.historical.get(0);
            String key = r != null ? r.getSpeciesKey() : "";
            String title = speciesCatalog != null ? speciesCatalog.getDisplayName(key) : key;
            return (title != null && !title.trim().isEmpty()) ? title.trim() : "Historical record";
        }
        return "Observation";
    }

    private double calculateWeight(String scanDate) {
        try {
            long scanTime = Long.parseLong(scanDate);
            long currentTime = System.currentTimeMillis();
            long daysSinceScan = (currentTime - scanTime) / (1000 * 60 * 60 * 24);
            if (daysSinceScan < 30) {
                return 1.0 - (daysSinceScan / 30.0);
            }
            return 0.1;
        } catch (Exception e) {
            return 0.5;
        }
    }

    public void toggleHeatmap(GoogleMap googleMap) {
        if (scanHeatmapOverlay == null && captureHeatmapOverlay == null) {
            List<ScanItem> scans = filterScansForMap(LayerMode.ALL, null, null);
            List<CaptureItem> captures = filterCapturesForMap(allCaptures);
            addScanHeatmapLayer(googleMap, scans);
            addCaptureHeatmapLayer(googleMap, captures, scans);
            return;
        }
        if (heatmapVisible) {
            if (scanHeatmapOverlay != null) {
                scanHeatmapOverlay.remove();
                scanHeatmapOverlay = null;
            }
            if (captureHeatmapOverlay != null) {
                captureHeatmapOverlay.remove();
                captureHeatmapOverlay = null;
            }
            heatmapVisible = false;
        } else {
            List<ScanItem> scans = filterScansForMap(LayerMode.ALL, null, null);
            List<CaptureItem> captures = filterCapturesForMap(allCaptures);
            addScanHeatmapLayer(googleMap, scans);
            addCaptureHeatmapLayer(googleMap, captures, scans);
            heatmapVisible = true;
        }
    }

    /** Called by {@link MapsActivity} to apply user-selected filters. */
    public void setMapFilters(@Nullable String speciesKey,
                              @Nullable String year,
                              @Nullable String semester,
                              boolean showHistoricalPins,
                              boolean showHeatmap) {
        this.filterSpeciesKey = (speciesKey != null && !speciesKey.trim().isEmpty()) ? speciesKey.trim() : null;
        this.filterYear = (year != null && !year.trim().isEmpty()) ? year.trim() : null;
        this.filterSemester = (semester != null && !semester.trim().isEmpty()) ? semester.trim() : null;
        this.showHistoricalPins = showHistoricalPins;
        this.showHeatmap = showHeatmap;
        if (googleMap != null) {
            applyMapContent();
        }
    }

    private String extractYearFromMillis(String millisString) {
        try {
            long millis = Long.parseLong(millisString);
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(millis);
            return String.valueOf(cal.get(java.util.Calendar.YEAR));
        } catch (Exception e) {
            return "";
        }
    }

    private String formatDate(String timestamp) {
        try {
            long time = Long.parseLong(timestamp);
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(
                    "MMM dd, yyyy HH:mm", java.util.Locale.getDefault());
            return sdf.format(new java.util.Date(time));
        } catch (Exception e) {
            return timestamp;
        }
    }

    private BitmapDescriptor createMarkerIconFromImage(String imagePath) {
        if (imagePath == null || imagePath.isEmpty()) {
            return null;
        }
        try {
            Bitmap originalBitmap = null;
            if (!imagePath.startsWith("content://") && !imagePath.startsWith("file://")) {
                File imageFile = new File(imagePath);
                if (imageFile.exists()) {
                    originalBitmap = BitmapFactory.decodeFile(imagePath);
                }
            }
            if (originalBitmap == null) {
                Uri imageUri;
                if (imagePath.startsWith("file://")) {
                    imageUri = Uri.parse(imagePath);
                } else if (imagePath.startsWith("content://")) {
                    imageUri = Uri.parse(imagePath);
                } else {
                    imageUri = Uri.fromFile(new File(imagePath));
                }
                try {
                    InputStream inputStream = getContext().getContentResolver().openInputStream(imageUri);
                    originalBitmap = BitmapFactory.decodeStream(inputStream);
                    if (inputStream != null) {
                        inputStream.close();
                    }
                } catch (FileNotFoundException e) {
                    File imageFile = new File(imagePath);
                    if (imageFile.exists()) {
                        originalBitmap = BitmapFactory.decodeFile(imagePath);
                    }
                }
            }
            if (originalBitmap == null) {
                return null;
            }
            int markerSize = (int) (120 * getResources().getDisplayMetrics().density);
            Bitmap resizedBitmap = Bitmap.createScaledBitmap(originalBitmap, markerSize, markerSize, true);
            Bitmap circularBitmap = getCircularBitmap(resizedBitmap);
            return BitmapDescriptorFactory.fromBitmap(circularBitmap);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private Bitmap getCircularBitmap(Bitmap bitmap) {
        int size = Math.min(bitmap.getWidth(), bitmap.getHeight());
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        final Paint paint = new Paint();
        final Rect rect = new Rect(0, 0, size, size);
        final RectF rectF = new RectF(rect);
        paint.setAntiAlias(true);
        canvas.drawARGB(0, 0, 0, 0);
        paint.setColor(Color.WHITE);
        canvas.drawOval(rectF, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(bitmap, rect, rect, paint);
        paint.setXfermode(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(8);
        canvas.drawOval(rectF, paint);
        return output;
    }

    private class CustomInfoWindowAdapter implements InfoWindowAdapter {
        @Override
        public View getInfoWindow(@NonNull Marker marker) {
            return null;
        }

        @Override
        public View getInfoContents(@NonNull Marker marker) {
            LocationBundle b = bundlesByMarker.get(marker);
            if (b == null) {
                return null;
            }

            View view = LayoutInflater.from(getContext()).inflate(R.layout.custom_info_window, null);
            TextView tvTitle = view.findViewById(R.id.tvTitle);
            ImageView ivImage = view.findViewById(R.id.ivImage);
            TextView tvCoordinates = view.findViewById(R.id.tvCoordinates);
            TextView tvDate = view.findViewById(R.id.tvDate);
            TextView tvRecordSource = view.findViewById(R.id.tvRecordSource);

            String mode = null;
            try {
                Object t = marker.getTag();
                if (t != null) mode = String.valueOf(t);
            } catch (Exception ignored) {
            }

            ScanItem scan = null;
            CaptureItem capture = null;
            BmsHistoricalRecord historical = null;

            if ("CAPTURE".equals(mode)) {
                capture = b.hasCaptures() ? b.captures.get(0) : null;
            } else if ("HISTORICAL".equals(mode)) {
                historical = b.hasHistorical() ? b.historical.get(0) : null;
            } else if ("SCAN".equals(mode) || mode == null) {
                scan = b.hasScans() ? b.scans.get(0) : null;
                // AUTO fallback if there is no scan in this bundle.
                if (mode == null && scan == null) {
                    capture = b.hasCaptures() ? b.captures.get(0) : null;
                    if (capture == null) historical = b.hasHistorical() ? b.historical.get(0) : null;
                }
            }

            if (scan != null) {
                tvRecordSource.setVisibility(View.GONE);
                String title = scan.getSpeciesName() != null && !scan.getSpeciesName().isEmpty()
                        ? scan.getSpeciesName()
                        : "Unknown Species";
                tvTitle.setText(title);
                loadImageIntoInfoWindow(scan.getImagePath(), ivImage);
                if (scan.getLatitude() != null && scan.getLongitude() != null) {
                    tvCoordinates.setText(String.format("%.6f, %.6f", scan.getLatitude(), scan.getLongitude()));
                } else {
                    tvCoordinates.setVisibility(View.GONE);
                }
                tvDate.setText("Scanned: " + formatDate(scan.getScanDate()));
                if (tvRecordSource != null) {
                    tvRecordSource.setVisibility(View.VISIBLE);
                    tvRecordSource.setText(b.sourcesLabel());
                }
                return view;
            }

            if (capture != null) {
                String title = (capture.getCommonName() != null && !capture.getCommonName().trim().isEmpty())
                        ? capture.getCommonName().trim()
                        : "Captured species";
                tvTitle.setText(title);
                // Load capture image into the info window if present.
                String url = capture.getPhotoUrl() != null ? capture.getPhotoUrl().trim() : "";
                if (!url.isEmpty()) {
                    Bitmap cached = infoWindowBitmapCache.get(url);
                    if (cached != null) {
                        ivImage.setImageBitmap(cached);
                        ivImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    } else {
                        ivImage.setImageResource(R.drawable.hmslogo2);
                        ivImage.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                        try {
                            com.bumptech.glide.Glide.with(requireContext())
                                    .asBitmap()
                                    .load(url)
                                    .centerCrop()
                                    .into(new com.bumptech.glide.request.target.CustomTarget<Bitmap>() {
                                        @Override
                                        public void onResourceReady(@NonNull Bitmap resource,
                                                                    @Nullable com.bumptech.glide.request.transition.Transition<? super Bitmap> transition) {
                                            infoWindowBitmapCache.put(url, resource);
                                            // Refresh snapshot so the image appears.
                                            if (marker.isInfoWindowShown()) {
                                                marker.hideInfoWindow();
                                                marker.showInfoWindow();
                                            }
                                        }

                                        @Override
                                        public void onLoadCleared(@Nullable android.graphics.drawable.Drawable placeholder) {
                                        }
                                    });
                        } catch (Exception ignored) {
                        }
                    }
                } else {
                    ivImage.setImageResource(R.drawable.hmslogo2);
                    ivImage.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                }
                if (capture.getLatitude() != null && capture.getLongitude() != null) {
                    tvCoordinates.setText(String.format("%.6f, %.6f", capture.getLatitude(), capture.getLongitude()));
                } else {
                    tvCoordinates.setVisibility(View.GONE);
                }

                StringBuilder meta = new StringBuilder();
                if (capture.getScientificName() != null && !capture.getScientificName().trim().isEmpty()) {
                    meta.append(capture.getScientificName().trim()).append("\n");
                }
                if (capture.getDescription() != null && !capture.getDescription().trim().isEmpty()) {
                    meta.append(capture.getDescription().trim());
                }
                if (capture.getLocationName() != null && !capture.getLocationName().trim().isEmpty()) {
                    if (meta.length() > 0) meta.append("\n");
                    meta.append("Location: ").append(capture.getLocationName().trim());
                }
                if (capture.getStation() != null && !capture.getStation().trim().isEmpty()) {
                    if (meta.length() > 0) meta.append("\n");
                    meta.append("Station: ").append(capture.getStation().trim());
                }
                if (capture.getTimeOfArrival() != null && !capture.getTimeOfArrival().trim().isEmpty()) {
                    if (meta.length() > 0) meta.append("\n");
                    meta.append("Arrival: ").append(capture.getTimeOfArrival().trim());
                }
                if (capture.getNumberOfIndividuals() != null) {
                    if (meta.length() > 0) meta.append("\n");
                    meta.append("Individuals: ").append(capture.getNumberOfIndividuals());
                }
                if (capture.getModeOfObservation() != null && !capture.getModeOfObservation().trim().isEmpty()) {
                    if (meta.length() > 0) meta.append("\n");
                    meta.append("Mode: ").append(capture.getModeOfObservation().trim());
                }
                if (capture.getNotes() != null && !capture.getNotes().trim().isEmpty()) {
                    if (meta.length() > 0) meta.append("\n");
                    meta.append(capture.getNotes().trim());
                }
                if (meta.length() == 0) {
                    meta.append("Captured species entry");
                }
                tvDate.setText(meta.toString());
                tvRecordSource.setVisibility(View.VISIBLE);
                tvRecordSource.setText(b.sourcesLabel());
                return view;
            }

            if (historical == null && b.hasHistorical()) {
                historical = b.historical.get(0);
            }
            tvTitle.setText(speciesCatalog != null
                    ? speciesCatalog.getDisplayName(historical.getSpeciesKey())
                    : historical.getSpeciesKey());
            ivImage.setImageResource(R.drawable.hmslogo2);
            ivImage.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            tvCoordinates.setText(String.format("%.6f, %.6f", historical.getLatitude(), historical.getLongitude()));

            StringBuilder meta = new StringBuilder();
            meta.append("Historical record");
            if (historical.getYear() != null && !historical.getYear().isEmpty()) {
                meta.append(" · ").append(historical.getYear());
            }
            if (historical.getSemester() != null && !historical.getSemester().isEmpty()) {
                meta.append(" · ").append(historical.getSemester());
            }
            if (historical.getCount() != null) {
                meta.append(" · Count: ").append(historical.getCount());
            }
            if (historical.getSite() != null && !historical.getSite().isEmpty()) {
                meta.append("\nSite: ").append(historical.getSite());
                if (historical.getBarangay() != null && !historical.getBarangay().isEmpty()) {
                    meta.append(" (").append(historical.getBarangay()).append(")");
                }
            }
            if (historical.getStation() != null && !historical.getStation().isEmpty()) {
                meta.append("\nStation: ").append(historical.getStation());
            }
            if (historical.getTimeOfArrival() != null && !historical.getTimeOfArrival().isEmpty()) {
                meta.append("\nArrival: ").append(historical.getTimeOfArrival());
            }
            if (historical.getModeOfObservation() != null && !historical.getModeOfObservation().isEmpty()) {
                meta.append("\nMode: ").append(historical.getModeOfObservation());
            }
            if (historical.getElevationMasl() != null && !historical.getElevationMasl().isEmpty()) {
                meta.append("\nElevation: ").append(historical.getElevationMasl()).append(" MASL");
            }
            if (historical.getNotes() != null && !historical.getNotes().trim().isEmpty()) {
                meta.append("\n").append(historical.getNotes().trim());
            }
            tvDate.setText(meta.toString());

            tvRecordSource.setVisibility(View.VISIBLE);
            tvRecordSource.setText(b.sourcesLabel());
            return view;
        }

        private void loadImageIntoInfoWindow(String imagePath, ImageView imageView) {
            if (imagePath == null || imagePath.isEmpty()) {
                return;
            }
            try {
                // Remote URLs: load via Glide and refresh snapshot.
                if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
                    Bitmap cached = infoWindowBitmapCache.get(imagePath);
                    if (cached != null) {
                        imageView.setImageBitmap(cached);
                        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        return;
                    }
                    imageView.setImageResource(R.drawable.hmslogo2);
                    imageView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    com.bumptech.glide.Glide.with(requireContext())
                            .asBitmap()
                            .load(imagePath)
                            .centerCrop()
                            .into(new com.bumptech.glide.request.target.CustomTarget<Bitmap>() {
                                @Override
                                public void onResourceReady(@NonNull Bitmap resource,
                                                            @Nullable com.bumptech.glide.request.transition.Transition<? super Bitmap> transition) {
                                    infoWindowBitmapCache.put(imagePath, resource);
                                    imageView.setImageBitmap(resource);
                                    imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                                }

                                @Override
                                public void onLoadCleared(@Nullable android.graphics.drawable.Drawable placeholder) {
                                }
                            });
                    return;
                }
            } catch (Exception ignored) {
            }
            try {
                Bitmap bitmap = null;
                if (!imagePath.startsWith("content://") && !imagePath.startsWith("file://")) {
                    File imageFile = new File(imagePath);
                    if (imageFile.exists()) {
                        bitmap = BitmapFactory.decodeFile(imagePath);
                    }
                }
                if (bitmap == null) {
                    Uri imageUri;
                    if (imagePath.startsWith("file://")) {
                        imageUri = Uri.parse(imagePath);
                    } else if (imagePath.startsWith("content://")) {
                        imageUri = Uri.parse(imagePath);
                    } else {
                        imageUri = Uri.fromFile(new File(imagePath));
                    }
                    try {
                        InputStream inputStream = getContext().getContentResolver().openInputStream(imageUri);
                        bitmap = BitmapFactory.decodeStream(inputStream);
                        if (inputStream != null) {
                            inputStream.close();
                        }
                    } catch (FileNotFoundException e) {
                        File imageFile = new File(imagePath);
                        if (imageFile.exists()) {
                            bitmap = BitmapFactory.decodeFile(imagePath);
                        }
                    }
                }
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_maps, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Must be ready before onMapReady() reads it.
        speciesCatalog = new SpeciesCatalog(requireContext());

        SupportMapFragment mapFragment =
                (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.map);
        if (mapFragment != null) {
            mapFragment.getMapAsync(callback);
        }
    }
}
