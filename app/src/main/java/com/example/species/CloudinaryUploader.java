package com.example.species;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Uploads images to Cloudinary using an unsigned upload preset (see {@link CloudinaryConfig}).
 */
public final class CloudinaryUploader {
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build();

    private CloudinaryUploader() {}

    /**
     * Upload with optional {@code folder} (e.g. {@link CloudinaryFolders#CAPTURES}). Pass {@code null}
     * to use only the upload preset’s defaults.
     */
    public static void uploadImage(Context appContext, Uri imageUri, @Nullable String folder,
                                   CapturesRepository.UploadCallback callback) {
        if (!CloudinaryConfig.isConfigured()) {
            MAIN.post(() -> callback.onError("Cloudinary is not configured."));
            return;
        }
        final Context ctx = appContext.getApplicationContext();
        EXEC.execute(() -> {
            try {
                byte[] bytes = readAllBytes(ctx, imageUri);
                if (bytes == null || bytes.length == 0) {
                    MAIN.post(() -> callback.onError("Could not read the image."));
                    return;
                }
                String secureUrl = uploadBytes(bytes, folder);
                MAIN.post(() -> callback.onSuccess(secureUrl));
            } catch (Exception e) {
                String msg = e.getLocalizedMessage();
                if (msg == null || msg.isEmpty()) msg = "Cloudinary upload failed.";
                String finalMsg = msg;
                MAIN.post(() -> callback.onError(finalMsg));
            }
        });
    }

    /** Same as {@link #uploadImage(Context, Uri, String, CapturesRepository.UploadCallback)} with no folder. */
    public static void uploadImage(Context appContext, Uri imageUri, CapturesRepository.UploadCallback callback) {
        uploadImage(appContext, imageUri, null, callback);
    }

    private static byte[] readAllBytes(Context ctx, Uri uri) throws Exception {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IllegalStateException("Cannot open image.");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static String uploadBytes(byte[] imageBytes, @Nullable String folder) throws Exception {
        String cloud = CloudinaryConfig.cloudName();
        String preset = CloudinaryConfig.uploadPreset();
        String url = "https://api.cloudinary.com/v1_1/" + cloud + "/image/upload";

        // Do not send public_id here: many unsigned presets disallow client-side public_id.

        RequestBody fileBody = RequestBody.create(imageBytes, MediaType.parse("image/jpeg"));
        MultipartBody.Builder builder = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", preset)
                .addFormDataPart("file", "upload.jpg", fileBody);
        if (folder != null && !folder.trim().isEmpty()) {
            builder.addFormDataPart("folder", folder.trim());
        }
        MultipartBody body = builder.build();

        Request request = new Request.Builder().url(url).post(body).build();
        try (Response response = HTTP.newCall(request).execute()) {
            ResponseBody rb = response.body();
            String json = rb != null ? rb.string() : "";
            if (!response.isSuccessful()) {
                String err = parseErrorMessage(json);
                if (err != null) throw new IllegalStateException(err);
                throw new IllegalStateException("HTTP " + response.code());
            }
            JSONObject o = new JSONObject(json);
            String secure = o.optString("secure_url", "");
            if (secure.isEmpty()) {
                secure = o.optString("url", "");
            }
            if (secure.isEmpty()) throw new IllegalStateException("No image URL in response.");
            return secure;
        }
    }

    private static String parseErrorMessage(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (o.has("error")) {
                Object err = o.get("error");
                if (err instanceof JSONObject) {
                    return ((JSONObject) err).optString("message", null);
                }
                if (err instanceof String) {
                    return (String) err;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
