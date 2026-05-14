package com.example.species;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.AxisBase;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.ValueFormatter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Analytics screen: BarChart (MPAndroidChart) + detailed counts.
 * Data = counts per category. Species app uses local DB (scans grouped by species_name).
 */
public class analytics extends AppCompatActivity {
    private static final List<Integer> CHART_COLORS = Arrays.asList(
            Color.parseColor("#1F6B4F"),
            Color.parseColor("#D99A4E"),
            Color.parseColor("#5C8D7A"),
            Color.parseColor("#8BAE9B"),
            Color.parseColor("#C97C5D"),
            Color.parseColor("#6F8FA6"),
            Color.parseColor("#A17A8B"),
            Color.parseColor("#8C8456")
    );

    private BarChart barChart;
    private TextView tvTotalScans;
    private TextView tvUniqueSpecies;
    private TextView tvAnalyticsSummary;
    private LinearLayout containerSpeciesCounts;
    private TextView tvEmptyMessage;
    private int capturedSpeciesCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_analytics);
        if (SessionManager.redirectSpeciesManagerToAdmin(this)) {
            return;
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        tvTotalScans = findViewById(R.id.tvTotalScans);
        tvUniqueSpecies = findViewById(R.id.tvUniqueSpecies);
        tvAnalyticsSummary = findViewById(R.id.tvAnalyticsSummary);
        barChart = findViewById(R.id.barChart);
        containerSpeciesCounts = findViewById(R.id.containerSpeciesCounts);
        tvEmptyMessage = findViewById(R.id.tvEmptyMessage);
        BottomNavHelper.setup(this, R.id.nav_analytics);

        setupBarChart();
        loadData();
    }

    private void setupBarChart() {
        barChart.getDescription().setEnabled(false);
        barChart.getAxisRight().setEnabled(false);
        barChart.getLegend().setTextColor(Color.parseColor("#607066"));
        XAxis xAxis = barChart.getXAxis();
        xAxis.setTextColor(Color.parseColor("#607066"));
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setLabelRotationAngle(-18f);
        barChart.getAxisLeft().setTextColor(Color.parseColor("#607066"));
        barChart.getAxisLeft().setAxisMinimum(0f);
        // Force integer steps like 1,2,3... for count values.
        barChart.getAxisLeft().setGranularity(1f);
        barChart.getAxisLeft().setGranularityEnabled(true);
        barChart.getAxisLeft().setValueFormatter(new ValueFormatter() {
            @Override public String getFormattedValue(float value) {
                return String.valueOf(Math.round(value));
            }
        });
        barChart.setFitBars(true);
    }

    private void loadData() {
        DatabaseHelper dbHelper = new DatabaseHelper(this);
        List<ScanItem> allScans = dbHelper.getAllScans();

        Map<String, Integer> countBySpecies = new HashMap<>();
        for (ScanItem scan : allScans) {
            String name = scan.getSpeciesName();
            if (name == null || name.isEmpty()) {
                name = "Unknown";
            }
            countBySpecies.put(name, countBySpecies.getOrDefault(name, 0) + 1);
        }

        int total = allScans.size();
        tvTotalScans.setText(String.valueOf(total));
        // Repurposed stat: "Captured species" (user documented captures).
        tvUniqueSpecies.setText(String.valueOf(capturedSpeciesCount));
        tvAnalyticsSummary.setText(buildSummaryText(total, countBySpecies, capturedSpeciesCount));

        // Refresh captured species count from cloud.
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) {
            CapturesRepository.listForUser(u.getUid(), new CapturesRepository.ListCallback() {
                @Override public void onSuccess(List<CaptureItem> items) {
                    capturedSpeciesCount = items != null ? items.size() : 0;
                    runOnUiThread(() -> {
                        if (tvUniqueSpecies != null) tvUniqueSpecies.setText(String.valueOf(capturedSpeciesCount));
                        if (tvAnalyticsSummary != null) tvAnalyticsSummary.setText(buildSummaryText(total, countBySpecies, capturedSpeciesCount));
                    });
                }
                @Override public void onError(String message) {
                    // Keep cached value.
                }
            });
        }

        if (total == 0) {
            tvEmptyMessage.setVisibility(View.VISIBLE);
            containerSpeciesCounts.removeAllViews();
            barChart.setData(null);
            barChart.invalidate();
            return;
        }

        tvEmptyMessage.setVisibility(View.GONE);

        ArrayList<BarEntry> barEntries = new ArrayList<>();
        List<String> speciesOrder = new ArrayList<>(countBySpecies.keySet());
        java.util.Collections.sort(speciesOrder);

        int maxCount = 0;
        for (int i = 0; i < speciesOrder.size(); i++) {
            String species = speciesOrder.get(i);
            int count = countBySpecies.get(species);
            barEntries.add(new BarEntry(i, count));
            if (count > maxCount) maxCount = count;
        }

        BarDataSet barDataSet = new BarDataSet(barEntries, "Species count");
        barDataSet.setColors(buildChartColors(speciesOrder.size()));
        barDataSet.setValueTextColor(Color.parseColor("#17241D"));
        barDataSet.setValueTextSize(12f);
        barDataSet.setValueFormatter(new ValueFormatter() {
            @Override public String getBarLabel(BarEntry barEntry) {
                return String.valueOf(Math.round(barEntry.getY()));
            }
        });
        BarData barData = new BarData(barDataSet);
        barChart.setData(barData);
        barChart.getXAxis().setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value, AxisBase axis) {
                if (value >= 0 && value < speciesOrder.size()) {
                    return speciesOrder.get((int) value);
                }
                return "";
            }
        });
        barChart.getXAxis().setLabelCount(speciesOrder.size());
        // Make the Y axis scale based on real counts, not percentages.
        // Add a tiny headroom so the top label doesn't overlap the chart boundary.
        float axisMax = Math.max(3, maxCount + 1);
        barChart.getAxisLeft().setAxisMaximum(axisMax);
        // Prefer a small number of labels, but keep them as integers because granularity=1.
        int labelCount = (int) Math.min(6, axisMax + 1);
        barChart.getAxisLeft().setLabelCount(labelCount, false);
        barChart.invalidate();

        containerSpeciesCounts.removeAllViews();
        for (int i = 0; i < speciesOrder.size(); i++) {
            String species = speciesOrder.get(i);
            int count = countBySpecies.get(species);
            int accentColor = CHART_COLORS.get(i % CHART_COLORS.size());
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackgroundColor(Color.parseColor("#F7FBF8"));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowParams.bottomMargin = dp(8);
            row.setLayoutParams(rowParams);

            TextView label = new TextView(this);
            label.setText(species + " - ");
            label.setTextColor(Color.parseColor("#17241D"));
            label.setTextSize(15);
            label.setTypeface(null, android.graphics.Typeface.BOLD);
            label.setCompoundDrawablePadding(dp(8));
            label.setPadding(dp(2), 0, 0, 0);
            label.setCompoundDrawablesWithIntrinsicBounds(createColorDot(accentColor), null, null, null);

            TextView countTv = new TextView(this);
            countTv.setText(String.valueOf(count));
            countTv.setTextColor(accentColor);
            countTv.setTextSize(15);
            countTv.setTypeface(null, android.graphics.Typeface.BOLD);

            row.addView(label);
            row.addView(countTv);
            containerSpeciesCounts.addView(row);
        }

    }

    private List<Integer> buildChartColors(int itemCount) {
        List<Integer> colors = new ArrayList<>();
        for (int i = 0; i < itemCount; i++) {
            colors.add(CHART_COLORS.get(i % CHART_COLORS.size()));
        }
        return colors;
    }

    private String buildSummaryText(int total, Map<String, Integer> countBySpecies, int capturedCount) {
        if (total == 0 || countBySpecies.isEmpty()) {
            if (capturedCount > 0) {
                return String.format(
                        Locale.getDefault(),
                        "Scans: %d. Captures: %d. Captures are your manually documented species entries.",
                        total,
                        capturedCount
                );
            }
            return "Scans are your saved detections. Captures are your manually documented species entries.";
        }

        String topSpecies = null;
        int topCount = 0;
        for (Map.Entry<String, Integer> entry : countBySpecies.entrySet()) {
            if (entry.getValue() > topCount) {
                topSpecies = entry.getKey();
                topCount = entry.getValue();
            }
        }

        if (topSpecies == null) {
            return "This summary updates from the records stored on your device.";
        }

        return String.format(
                Locale.getDefault(),
                "Scans: %d • Captures: %d. Most recorded scan: %s (%d).",
                total,
                capturedCount,
                topSpecies,
                topCount
        );
    }

    private android.graphics.drawable.GradientDrawable createColorDot(int color) {
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setSize(dp(10), dp(10));
        return dot;
    }

    private int dp(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
}
