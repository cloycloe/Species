package com.example.species;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.TileOverlayOptions;
import com.google.android.gms.maps.model.TileOverlay;
import com.google.maps.android.heatmaps.HeatmapTileProvider;
import com.google.maps.android.heatmaps.Gradient;
import com.google.firebase.auth.FirebaseAuth;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import android.graphics.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Small, read-only map preview for historical dataset.
 */
public class HistoricalMiniMapFragment extends Fragment {

    public static final String ARG_SPECIES  = "species";
    public static final String ARG_YEAR     = "year";
    public static final String ARG_SEMESTER = "semester";
    public static final String ARG_INTERACTIVE = "interactive";
    /** When false, skip Firestore capture pins (e.g. admin home preview — use full map for that). Default true. */
    public static final String ARG_INCLUDE_CAPTURE_PINS = "include_capture_pins";

    private final OnMapReadyCallback callback = new OnMapReadyCallback() {
        @Override
        public void onMapReady(@NonNull GoogleMap map) {
            Bundle args = getArguments();
            boolean interactive = args != null && args.getBoolean(ARG_INTERACTIVE, false);

            map.getUiSettings().setMapToolbarEnabled(false);
            map.getUiSettings().setCompassEnabled(interactive);
            map.getUiSettings().setZoomControlsEnabled(interactive);
            map.getUiSettings().setScrollGesturesEnabled(interactive);
            map.getUiSettings().setZoomGesturesEnabled(interactive);
            map.getUiSettings().setRotateGesturesEnabled(false);
            map.getUiSettings().setTiltGesturesEnabled(false);

            SpeciesCatalog catalog = new SpeciesCatalog(requireContext());
            List<BmsHistoricalRecord> records = HistoricalObservationsLoader.load(requireContext(), catalog);

            String speciesFilter  = args != null ? args.getString(ARG_SPECIES, null) : null;
            String yearFilter     = args != null ? args.getString(ARG_YEAR, null)    : null;
            String semesterFilter = args != null ? args.getString(ARG_SEMESTER, null): null;

            // Normal users: show historical only after picking a filter.
            // Species managers: can preview all historical (same default year rules) without a filter.
            boolean hasAnyFilter = (speciesFilter != null && !speciesFilter.trim().isEmpty())
                    || (yearFilter != null && !yearFilter.trim().isEmpty())
                    || (semesterFilter != null && !semesterFilter.trim().isEmpty());
            boolean isAdmin = new SessionManager(requireContext()).isSpeciesManager();

            LatLng center = new LatLng(6.7165, 126.1153);
            boolean has = false;
            map.clear();
            TileOverlay heat = null;
            List<LatLng> heatPoints = new ArrayList<>();

            if (!hasAnyFilter && !isAdmin) {
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(center, 9.5f));
                return;
            }

            for (BmsHistoricalRecord r : records) {
                if (r.getSpeciesKey() == null || r.getSpeciesKey().trim().isEmpty()) {
                    continue;
                }
                // Species filter: if set, match; otherwise show all
                if (speciesFilter != null && !speciesFilter.equalsIgnoreCase(r.getSpeciesKey().trim())) {
                    continue;
                }
                // Year filter
                if (yearFilter != null) {
                    if (r.getYear() == null || !yearFilter.equals(r.getYear().trim())) {
                        continue;
                    }
                } else {
                    if (r.getYear() != null) {
                        try {
                            if (Integer.parseInt(r.getYear().trim()) < 2023) continue;
                        } catch (Exception ignored) {}
                    }
                }
                // Semester filter
                if (semesterFilter != null) {
                    String sem = r.getSemester() != null ? r.getSemester().trim() : "";
                    if (!semesterFilter.equalsIgnoreCase(sem)) continue;
                }

                LatLng pos = new LatLng(r.getLatitude(), r.getLongitude());
                if (!has) {
                    center = pos;
                    has = true;
                }

                // Add pins + a vibrant green heat spot to match user map.
                map.addMarker(new MarkerOptions()
                        .position(pos)
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN))
                        .alpha(0.98f));
                heatPoints.add(pos);
            }

            if (!heatPoints.isEmpty()) {
                int[] colors = {
                        Color.argb(0, 0, 0, 0),
                        Color.argb(140, 46, 125, 50),
                        Color.argb(210, 46, 125, 50),
                        Color.argb(235, 46, 125, 50)
                };
                float[] startPoints = {0.0f, 0.35f, 0.7f, 1.0f};
                Gradient gradient = new Gradient(colors, startPoints);

                HeatmapTileProvider provider = new HeatmapTileProvider.Builder()
                        .data(heatPoints)
                        .radius(50)
                        .gradient(gradient)
                        .opacity(0.75f)
                        .build();
                heat = map.addTileOverlay(new TileOverlayOptions().tileProvider(provider));
            }

            map.moveCamera(CameraUpdateFactory.newLatLngZoom(center, has ? 10.5f : 9.5f));

            boolean includeCapturePins = args == null || args.getBoolean(ARG_INCLUDE_CAPTURE_PINS, true);
            if (includeCapturePins
                    && isAdmin
                    && FirebaseAvailability.isConfigured(requireContext())
                    && NetworkAvailability.isOnline(requireContext())
                    && FirebaseAuth.getInstance().getCurrentUser() != null) {
                CapturesRepository.listAll(new CapturesRepository.ListCallback() {
                    @Override
                    public void onSuccess(List<CaptureItem> items) {
                        if (!isAdded()) return;
                        for (CaptureItem c : items) {
                            if (c == null || c.getLatitude() == null || c.getLongitude() == null) continue;
                            String t = c.getCommonName();
                            if (t == null || t.trim().isEmpty()) t = "Captured species";
                            map.addMarker(new MarkerOptions()
                                    .position(new LatLng(c.getLatitude(), c.getLongitude()))
                                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_YELLOW))
                                    .alpha(0.95f)
                                    .title(t.trim()));
                        }
                    }

                    @Override
                    public void onError(String message) {
                        // Mini-map still shows historical layer.
                    }
                });
            }
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_historical_mini_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.miniMap);
        if (mapFragment != null) {
            mapFragment.getMapAsync(callback);
        }
    }
}

