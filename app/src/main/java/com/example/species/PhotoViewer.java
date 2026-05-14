package com.example.species;

import android.app.Activity;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.view.ViewGroup;
import android.view.Window;

import androidx.appcompat.app.AlertDialog;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.storage.FirebaseStorage;

/** Simple full-screen photo viewer for capture thumbnails. */
public final class PhotoViewer {
    private PhotoViewer() {}

    public static void show(Activity activity, String url) {
        if (activity == null || url == null || url.trim().isEmpty()) return;

        final String safeUrl = url.trim();
        View content = activity.getLayoutInflater().inflate(R.layout.dialog_photo_viewer, null, false);
        ImageView iv = content.findViewById(R.id.ivPhotoFull);
        ProgressBar pb = content.findViewById(R.id.pbPhotoLoading);
        if (pb != null) pb.setVisibility(View.VISIBLE);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity, R.style.Theme_Species_RoundedDialog)
                .setView(content)
                .create();
        dialog.setOnShowListener(d -> {
            Window w = dialog.getWindow();
            if (w != null) {
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
        });
        content.setOnClickListener(v -> dialog.dismiss());
        dialog.show();

        Runnable hideLoading = () -> {
            try {
                if (pb != null) pb.setVisibility(View.GONE);
            } catch (Exception ignored) {
            }
        };

        // Fail-safe: if the network stack hangs and Glide never calls back,
        // stop spinning so the UI doesn't look frozen.
        try {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                try {
                    if (pb != null && pb.getVisibility() == View.VISIBLE) {
                        hideLoading.run();
                        UiMessages.show(activity, "Unable to load photo.");
                    }
                } catch (Exception ignored) {
                }
            }, 20000);
        } catch (Exception ignored) {
        }

        RequestListener<android.graphics.drawable.Drawable> listener = new RequestListener<android.graphics.drawable.Drawable>() {
            @Override
            public boolean onLoadFailed(GlideException e,
                                       Object model,
                                       Target<android.graphics.drawable.Drawable> target,
                                       boolean isFirstResource) {
                hideLoading.run();
                UiMessages.show(activity, "Unable to load photo.");
                return false;
            }

            @Override
            public boolean onResourceReady(android.graphics.drawable.Drawable resource,
                                           Object model,
                                           Target<android.graphics.drawable.Drawable> target,
                                           DataSource dataSource,
                                           boolean isFirstResource) {
                hideLoading.run();
                return false;
            }
        };

        // Some DB rows can store Firebase Storage URLs (gs://...). Resolve to a downloadable URL first.
        if (safeUrl.startsWith("gs://")) {
            try {
                FirebaseStorage.getInstance()
                        .getReferenceFromUrl(safeUrl)
                        .getDownloadUrl()
                        .addOnSuccessListener(u -> {
                            String real = u != null ? u.toString() : "";
                            if (real.isEmpty()) {
                                hideLoading.run();
                                UiMessages.show(activity, "Unable to load photo.");
                                return;
                            }
                            Glide.with(content)
                                    .load(real)
                                    .apply(RequestOptions.timeoutOf(15000))
                                    .fitCenter()
                                    .listener(listener)
                                    .into(iv);
                        })
                        .addOnFailureListener(err -> {
                            hideLoading.run();
                            UiMessages.show(activity, "Unable to load photo.");
                        });
                return;
            } catch (Exception ignored) {
                // Fall through to default loader.
            }
        }

        // Default: let Glide infer the model type from the string (http(s), content://, file://, etc.)
        Glide.with(content)
                .load(safeUrl)
                .apply(RequestOptions.timeoutOf(15000))
                .fitCenter()
                .listener(listener)
                .into(iv);
    }
}

