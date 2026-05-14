package com.example.species;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import org.json.JSONObject;
import org.tensorflow.lite.DataType;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import com.example.species.ml.ModelUnquant;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Same structure as bananaFINAL: use generated ML model class,
 * TensorBuffer input (1,224,224,3), manual pixel normalization /255,
 * model.process() then argmax on output float array.
 */
public class SpeciesClassifier {
    private static final String TAG = "SpeciesClassifier";
    private static final String LABELS_FILE = "labels.txt";
    private static final int IMAGE_SIZE = 224;

    /**
     * Conservative rejection threshold for images outside the trained dataset.
     * This helps reduce weak false matches without changing the scan flow.
     */
    private static final float UNDEFINED_CONFIDENCE_THRESHOLD = 0.8f;

    private Map<Integer, String> classLabels;
    private Map<String, JSONObject> classDescriptions;
    private Context context;

    public SpeciesClassifier(Context context) {
        this.context = context;
        loadClassLabels();
        loadClassDescriptions();
        Log.d(TAG, "Classifier ready. Labels: " + (classLabels != null ? classLabels.size() : 0));
    }

    private void loadClassLabels() {
        classLabels = new HashMap<>();
        try {
            InputStream inputStream = null;
            try {
                inputStream = context.getAssets().open(LABELS_FILE);
            } catch (Exception e) {
                inputStream = context.getAssets().open("ml/" + LABELS_FILE);
            }
            if (inputStream == null) {
                Log.e(TAG, "labels.txt not found in assets or assets/ml/");
                return;
            }
            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    int spaceIdx = line.indexOf(' ');
                    if (spaceIdx <= 0) continue;
                    int index = Integer.parseInt(line.substring(0, spaceIdx).trim());
                    String label = line.substring(spaceIdx + 1).trim();
                    classLabels.put(index, label);
                }
                reader.close();
            } finally {
                inputStream.close();
            }
            Log.d(TAG, "Class labels loaded: " + classLabels.size());
        } catch (Exception e) {
            Log.e(TAG, "Error loading labels from assets. Try placing labels.txt in src/main/assets.", e);
        }
    }

    private void loadClassDescriptions() {
        classDescriptions = new HashMap<>();
        try {
            int resId = context.getResources().getIdentifier("class_descriptions", "raw", context.getPackageName());
            if (resId == 0) return;
            InputStream inputStream = context.getResources().openRawResource(resId);
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
            reader.close();
            JSONObject jsonObject = new JSONObject(json.toString());
            Iterator<String> keys = jsonObject.keys();
            while (keys.hasNext()) {
                String className = keys.next();
                classDescriptions.put(className, jsonObject.getJSONObject(className));
            }
            Log.d(TAG, "Class descriptions loaded: " + classDescriptions.size());
        } catch (Exception e) {
            Log.e(TAG, "Error loading class descriptions", e);
        }
    }

    public DetectionResult classify(Bitmap bitmap) {
        if (classLabels == null || classLabels.isEmpty()) {
            return new DetectionResult("Unknown", "Labels not loaded", null);
        }
        try {
            // Same as bananaFINAL: 1,224,224,3 float input, pixel normalization (val - 0) / 255
            Bitmap scaled = bitmap.getWidth() == IMAGE_SIZE && bitmap.getHeight() == IMAGE_SIZE
                    ? bitmap
                    : Bitmap.createScaledBitmap(bitmap, IMAGE_SIZE, IMAGE_SIZE, false);

            TensorBuffer inputFeature0 = TensorBuffer.createFixedSize(new int[]{1, IMAGE_SIZE, IMAGE_SIZE, 3}, DataType.FLOAT32);
            ByteBuffer byteBuffer = ByteBuffer.allocateDirect(4 * IMAGE_SIZE * IMAGE_SIZE * 3);
            byteBuffer.order(ByteOrder.nativeOrder());

            int[] intValues = new int[IMAGE_SIZE * IMAGE_SIZE];
            scaled.getPixels(intValues, 0, scaled.getWidth(), 0, 0, scaled.getWidth(), scaled.getHeight());
            int pixel = 0;
            int IMAGE_MEAN = 0;
            float IMAGE_STD = 255.0f;
            for (int i = 0; i < IMAGE_SIZE; ++i) {
                for (int j = 0; j < IMAGE_SIZE; ++j) {
                    final int val = intValues[pixel++];
                    byteBuffer.putFloat((((val >> 16) & 0xFF) - IMAGE_MEAN) / IMAGE_STD);
                    byteBuffer.putFloat((((val >> 8) & 0xFF) - IMAGE_MEAN) / IMAGE_STD);
                    byteBuffer.putFloat((((val) & 0xFF) - IMAGE_MEAN) / IMAGE_STD);
                }
            }
            inputFeature0.loadBuffer(byteBuffer);

            ModelUnquant model = ModelUnquant.newInstance(context);
            ModelUnquant.Outputs outputs = model.process(inputFeature0);
            TensorBuffer outputFeature0 = outputs.getOutputFeature0AsTensorBuffer();
            float[] confidences = outputFeature0.getFloatArray();
            model.close();

            int maxPos = 0;
            float maxConfidence = confidences[0];
            for (int i = 1; i < confidences.length; i++) {
                if (confidences[i] > maxConfidence) {
                    maxConfidence = confidences[i];
                    maxPos = i;
                }
            }

            float confidencePercent = maxConfidence * 100f;

            if (maxConfidence < UNDEFINED_CONFIDENCE_THRESHOLD) {
                Log.d(TAG, "Undefined image. maxConfidence=" + maxConfidence);
                return new DetectionResult(
                        "Undefined Image",
                        "The image may be outside the trained dataset. Try a clearer photo of a supported species.",
                        null,
                        confidencePercent
                );
            }

            String className = classLabels.get(maxPos);
            if (className == null) {
                className = "Unknown";
            }
            String description = getDescription(className);
            JSONObject details = classDescriptions.get(className);
            // Apply cached admin overrides (display-only, does not affect ML).
            JSONObject merged = SpeciesOverridesCache.mergedDetails(context, className, details);
            String mergedDescription = description;
            try {
                if (merged != null && merged.has("description")) {
                    mergedDescription = merged.optString("description", description);
                }
            } catch (Exception ignored) {}
            return new DetectionResult(className, mergedDescription, merged, confidencePercent);

        } catch (Exception e) {
            Log.e(TAG, "Error during classification", e);
            return new DetectionResult("Unknown", "Error during classification", null, null);
        }
    }

    private String getDescription(String className) {
        try {
            JSONObject details = classDescriptions.get(className);
            // Prefer cached override description if present.
            JSONObject merged = SpeciesOverridesCache.mergedDetails(context, className, details);
            if (merged != null && merged.has("description")) {
                return merged.optString("description", "No description available");
            }
            if (details != null && details.has("description")) {
                return details.getString("description");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting description", e);
        }
        return "No description available";
    }

    public JSONObject getClassDetails(String className) {
        return classDescriptions.get(className);
    }

    public void close() {
        // No held model reference; model is created and closed per classify()
    }

    public static class DetectionResult {
        private final String className;
        private final String description;
        private final JSONObject details;
        private final Float confidencePercent;

        public DetectionResult(String className, String description, JSONObject details) {
            this(className, description, details, null);
        }

        public DetectionResult(String className, String description, JSONObject details, Float confidencePercent) {
            this.className = className;
            this.description = description;
            this.details = details;
            this.confidencePercent = confidencePercent;
        }

        /** Accuracy/confidence as percentage (0–100), or null if not available. */
        public Float getConfidencePercent() {
            return confidencePercent;
        }

        public String getClassName() {
            return className;
        }

        public String getDescription() {
            return description;
        }

        public JSONObject getDetails() {
            return details;
        }

        public String getScientificName() {
            try {
                if (details != null && details.has("scientific_name")) {
                    return details.getString("scientific_name");
                }
            } catch (Exception e) { }
            return null;
        }

        public String getHabitat() {
            try {
                if (details != null && details.has("habitat")) {
                    return details.getString("habitat");
                }
            } catch (Exception e) { }
            return null;
        }

        public String getCharacteristics() {
            try {
                if (details != null && details.has("characteristics")) {
                    return details.getString("characteristics");
                }
            } catch (Exception e) { }
            return null;
        }
    }
}
