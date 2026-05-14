package com.example.species;

import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;

public final class BottomNavHelper {
    private BottomNavHelper() {
    }

    public static void setup(AppCompatActivity activity, int selectedItemId) {
        BottomNavigationView bottomNavigationView = activity.findViewById(R.id.bottomNavigation);
        if (bottomNavigationView == null) {
            return;
        }

        bottomNavigationView.setSelectedItemId(selectedItemId);
        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == selectedItemId) {
                return true;
            }

            Class<?> targetActivity = getTargetActivity(itemId);
            if (targetActivity == null) {
                return false;
            }

            Intent intent = new Intent(activity, targetActivity);
            activity.startActivity(intent);
            // Bottom tabs: subtle fade-through
            activity.overridePendingTransition(R.anim.fade_through_enter, R.anim.fade_through_exit);
            activity.finish();
            return true;
        });
    }

    private static Class<?> getTargetActivity(int itemId) {
        if (itemId == R.id.nav_dashboard) {
            return dashboard.class;
        }
        if (itemId == R.id.nav_scan) {
            return ScanNow.class;
        }
        if (itemId == R.id.nav_maps) {
            return MapsActivity.class;
        }
        if (itemId == R.id.nav_history) {
            return history.class;
        }
        if (itemId == R.id.nav_analytics) {
            return analytics.class;
        }
        return null;
    }
}
