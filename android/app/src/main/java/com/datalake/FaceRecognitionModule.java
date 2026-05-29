package com.datalake;

import com.facebook.react.bridge.*;
import com.datalake.core.*;
import com.datalake.db.EmbeddingDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

/**
 * React Native Native Module for Offline Face Recognition
 * Hackathon 7.0 - Datalake 3.0 Integration
 */
public class FaceRecognitionModule extends ReactContextBaseJavaModule {

    private final FaceEmbeddingExtractor embeddingExtractor;
    private final LivenessDetector livenessDetector;
    private final FaceMatcher faceMatcher;
    private final EmbeddingDatabase db;

    public FaceRecognitionModule(ReactApplicationContext context) {
        super(context);
        embeddingExtractor = new FaceEmbeddingExtractor(context);
        livenessDetector = new LivenessDetector();
        faceMatcher = new FaceMatcher();
        db = new EmbeddingDatabase(context);
    }

    @Override
    public String getName() {
        return "FaceRecognition";
    }

    /**
     * Enroll a new user face into local database
     * @param userId - unique employee/user ID
     * @param base64Image - base64 encoded JPEG image
     * @param promise - resolves with success message or rejects with error
     */
    @ReactMethod
    public void enrollFace(String userId, String base64Image, Promise promise) {
        try {
            Bitmap bmp = decodeBase64(base64Image);
            float[] embedding = embeddingExtractor.extract(bmp);
            if (embedding == null) {
                promise.reject("NO_FACE", "No face detected in image");
                return;
            }
            db.saveEmbedding(userId, embedding);
            promise.resolve("Enrolled successfully for user: " + userId);
        } catch (Exception e) {
            promise.reject("ENROLL_ERROR", e.getMessage());
        }
    }

    /**
     * Verify identity against enrolled faces
     * @param base64Image - base64 encoded JPEG image
     * @param promise - resolves with {userId, confidence, matched, processingTimeMs}
     */
    @ReactMethod
    public void verifyFace(String base64Image, Promise promise) {
        long startTime = System.currentTimeMillis();
        try {
            Bitmap bmp = decodeBase64(base64Image);
            float[] queryEmbedding = embeddingExtractor.extract(bmp);
            if (queryEmbedding == null) {
                promise.reject("NO_FACE", "No face detected in image");
                return;
            }

            FaceMatcher.MatchResult result = faceMatcher.findBestMatch(
                queryEmbedding, db.getAllEmbeddings()
            );
            long elapsed = System.currentTimeMillis() - startTime;

            if (result.matched) {
                db.logAttendance(result.userId, result.confidence);
            }

            WritableMap response = Arguments.createMap();
            response.putString("userId", result.userId != null ? result.userId : "");
            response.putDouble("confidence", result.confidence);
            response.putBoolean("matched", result.matched);
            response.putDouble("processingTimeMs", elapsed);
            promise.resolve(response);

        } catch (Exception e) {
            promise.reject("VERIFY_ERROR", e.getMessage());
        }
    }

    /**
     * Run liveness detection on a sequence of camera frames
     * @param base64Frames - ReadableArray of base64 encoded frames (min 5)
     * @param promise - resolves with boolean (true = live person)
     */
    @ReactMethod
    public void checkLiveness(ReadableArray base64Frames, Promise promise) {
        try {
            boolean isLive = livenessDetector.analyze(base64Frames, this);
            promise.resolve(isLive);
        } catch (Exception e) {
            promise.reject("LIVENESS_ERROR", e.getMessage());
        }
    }

    /**
     * Delete all local attendance records (call after AWS sync)
     */
    @ReactMethod
    public void purgeAttendance(Promise promise) {
        try {
            db.purgeAfterSync();
            promise.resolve("Purge successful");
        } catch (Exception e) {
            promise.reject("PURGE_ERROR", e.getMessage());
        }
    }

    // Helper: decode base64 string to Bitmap
    public Bitmap decodeBase64(String base64) {
        byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
    }
}
