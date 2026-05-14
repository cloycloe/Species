package com.example.species;

import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;

public final class AdminBottomNavHelper {
    private AdminBottomNavHelper() {
    }

    public static void setup(AppCompatActivity activity, int selectedItemId) {
        BottomNavigationView bottomNavigationView = activity.findViewById(R.id.adminBottomNavigation);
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
            activity.overridePendingTransition(R.anim.fade_through_enter, R.anim.fade_through_exit);
            activity.finish();
            return true;
        });
    }

    private static Class<?> getTargetActivity(int itemId) {
        if (itemId == R.id.nav_admin_home) {
            return AdminPanel.class;
        }
        if (itemId == R.id.nav_admin_scans) {
            return AdminUserScansActivity.class;
        }
        if (itemId == R.id.nav_admin_captures) {
            return AdminCapturesActivity.class;
        }
        if (itemId == R.id.nav_admin_records) {
            return AdminHistoricalActivity.class;
        }
        if (itemId == R.id.nav_admin_settings) {
            return AdminSettingsActivity.class;
        }
        return null;
    }
}
