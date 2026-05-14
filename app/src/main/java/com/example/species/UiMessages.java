package com.example.species;

import android.app.Activity;
import android.graphics.Color;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.android.material.snackbar.Snackbar;

/** Small helper for modern, consistent in-app messages (snackbars). */
public final class UiMessages {
    private UiMessages() {}

    public static void show(Activity activity, String message) {
        show(activity, message, null);
    }

    public static void show(Activity activity, String message, @Nullable View anchor) {
        if (activity == null) return;
        View root = activity.findViewById(android.R.id.content);
        if (root == null) return;

        Snackbar sb = Snackbar.make(root, message == null ? "" : message, Snackbar.LENGTH_SHORT);
        if (anchor != null) {
            sb.setAnchorView(anchor);
        } else {
            // If the screen uses bottom navigation, anchor above it when possible.
            View nav = activity.findViewById(R.id.bottomNavigation);
            if (nav == null) nav = activity.findViewById(R.id.adminBottomNavigation);
            if (nav != null) sb.setAnchorView(nav);
        }
        // Subtle, modern palette.
        sb.setBackgroundTint(Color.parseColor("#17241D"));
        sb.setTextColor(Color.WHITE);
        sb.show();
    }
}

