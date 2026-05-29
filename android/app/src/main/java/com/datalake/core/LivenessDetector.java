package com.datalake.core;

import android.graphics.Bitmap;
import com.facebook.react.bridge.ReadableArray;
import com.datalake.FaceRecognitionModule;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.android.gms.tasks.Tasks;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline Liveness Detection using ML Kit Face Detection
 * Anti-spoofing via blink detection + head movement tracking
 *
 * Challenge issued to user: Either BLINK or TURN HEAD slightly
 * This prevents photo/screen spoofing attacks
 */
public class LivenessDetector {

    // Liveness thresholds
    private static final float EYE_OPEN_THRESHOLD  = 0.75f;  // Eyes clearly open
    private static final float EYE_CLOSE_THRESHOLD = 0.30f;  // Eyes clearly closed (blink)
    private static final float HEAD_TURN_DEGREES   = 15.0f;  // Min rotation for head turn
    private static final int   MIN_FRAMES_REQUIRED = 5;

    private final FaceDetector detector;

    public LivenessDetector() {
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // eye open prob
            .setMinFaceSize(0.15f)
            .build();
        detector = FaceDetection.getClient(options);
    }

    /**
     * Analyze a sequence of frames for liveness
     * @param base64Frames - array of base64 frames (min 5 recommended)
     * @return true if liveness confirmed
     */
    public boolean analyze(ReadableArray base64Frames, FaceRecognitionModule module) {
        if (base64Frames.size() < MIN_FRAMES_REQUIRED) return false;

        List<FaceData> frameData = new ArrayList<>();

        for (int i = 0; i < base64Frames.size(); i++) {
            try {
                Bitmap bmp = module.decodeBase64(base64Frames.getString(i));
                FaceData data = extractFaceData(bmp);
                if (data != null) frameData.add(data);
            } catch (Exception ignored) {}
        }

        if (frameData.size() < MIN_FRAMES_REQUIRED) return false;

        boolean blinkDetected    = detectBlink(frameData);
        boolean headTurnDetected = detectHeadMovement(frameData);

        // Either blink OR head movement confirms a live person
        return blinkDetected || headTurnDetected;
    }

    /**
     * Detect blink: eyes open -> closed -> open cycle
     */
    private boolean detectBlink(List<FaceData> frames) {
        boolean eyesOpen   = false;
        boolean eyesClosed = false;

        for (FaceData f : frames) {
            float avgOpenProb = (f.leftEyeOpenProb + f.rightEyeOpenProb) / 2f;
            if (avgOpenProb > EYE_OPEN_THRESHOLD)  eyesOpen   = true;
            if (avgOpenProb < EYE_CLOSE_THRESHOLD) eyesClosed = true;
        }
        // Full blink = had open eyes AND closed eyes in same session
        return eyesOpen && eyesClosed;
    }

    /**
     * Detect head turn: Euler Y angle changes significantly
     */
    private boolean detectHeadMovement(List<FaceData> frames) {
        float minY = Float.MAX_VALUE;
        float maxY = Float.MIN_VALUE;

        for (FaceData f : frames) {
            minY = Math.min(minY, f.headEulerY);
            maxY = Math.max(maxY, f.headEulerY);
        }
        return (maxY - minY) > HEAD_TURN_DEGREES;
    }

    /**
     * Extract face landmark data from a single frame using ML Kit
     */
    private FaceData extractFaceData(Bitmap bitmap) {
        try {
            InputImage image = InputImage.fromBitmap(bitmap, 0);
            List<Face> faces = Tasks.await(detector.process(image));

            if (faces.isEmpty()) return null;
            Face face = faces.get(0); // Use largest/first face

            FaceData data = new FaceData();
            data.leftEyeOpenProb  = face.getLeftEyeOpenProbability()  != null
                ? face.getLeftEyeOpenProbability()  : 0.5f;
            data.rightEyeOpenProb = face.getRightEyeOpenProbability() != null
                ? face.getRightEyeOpenProbability() : 0.5f;
            data.smileProbability = face.getSmilingProbability()       != null
                ? face.getSmilingProbability()       : 0.0f;
            data.headEulerY = face.getHeadEulerAngleY(); // Left/right rotation
            data.headEulerX = face.getHeadEulerAngleX(); // Up/down rotation

            return data;

        } catch (Exception e) {
            return null;
        }
    }

    // Internal data class to hold per-frame face metrics
    static class FaceData {
        float leftEyeOpenProb;
        float rightEyeOpenProb;
        float smileProbability;
        float headEulerY;
        float headEulerX;
    }
}
