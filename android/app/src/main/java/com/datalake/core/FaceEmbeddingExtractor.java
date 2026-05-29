package com.datalake.core;

import android.content.Context;
import android.graphics.Bitmap;
import org.tensorflow.lite.Interpreter;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Extracts 128-dimensional face embeddings using MobileFaceNet TFLite model
 * Model file: assets/facenet_mobile.tflite (~5MB)
 * Input: 112x112 RGB image
 * Output: 128-dim L2-normalized embedding vector
 */
public class FaceEmbeddingExtractor {

    private static final int INPUT_SIZE = 112;
    private static final int EMBEDDING_SIZE = 128;
    private static final String MODEL_FILE = "facenet_mobile.tflite";

    private final Interpreter tflite;

    public FaceEmbeddingExtractor(Context context) {
        try {
            MappedByteBuffer model = loadModelFile(context, MODEL_FILE);
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2);       // Optimal for mid-range devices
            options.setUseNNAPI(true);      // Hardware acceleration (Snapdragon/MediaTek)
            tflite = new Interpreter(model, options);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load TFLite model: " + e.getMessage());
        }
    }

    /**
     * Extract face embedding from a Bitmap image
     * @param rawBitmap - input face image (any size, will be resized)
     * @return 128-dim L2-normalized float array, or null if extraction fails
     */
    public float[] extract(Bitmap rawBitmap) {
        if (rawBitmap == null) return null;

        try {
            Bitmap resized = Bitmap.createScaledBitmap(rawBitmap, INPUT_SIZE, INPUT_SIZE, true);
            ByteBuffer inputBuffer = preprocessImage(resized);

            float[][] outputEmbedding = new float[1][EMBEDDING_SIZE];
            tflite.run(inputBuffer, outputEmbedding);

            return l2Normalize(outputEmbedding[0]);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Preprocess bitmap to normalized float ByteBuffer
     * Normalization: pixel values mapped to [-1.0, 1.0]
     */
    private ByteBuffer preprocessImage(Bitmap bitmap) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3);
        buffer.order(ByteOrder.nativeOrder());

        int[] pixels = new int[INPUT_SIZE * INPUT_SIZE];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        for (int pixel : pixels) {
            // Normalize each channel to [-1, 1]
            buffer.putFloat(((pixel >> 16 & 0xFF) - 127.5f) / 127.5f); // R
            buffer.putFloat(((pixel >>  8 & 0xFF) - 127.5f) / 127.5f); // G
            buffer.putFloat(((pixel       & 0xFF) - 127.5f) / 127.5f); // B
        }
        return buffer;
    }

    /**
     * L2 normalization so cosine similarity = dot product
     */
    private float[] l2Normalize(float[] embedding) {
        float norm = 0f;
        for (float v : embedding) norm += v * v;
        norm = (float) Math.sqrt(norm);
        if (norm == 0) return embedding;
        for (int i = 0; i < embedding.length; i++) embedding[i] /= norm;
        return embedding;
    }

    private MappedByteBuffer loadModelFile(Context context, String filename) throws Exception {
        android.content.res.AssetFileDescriptor fd = context.getAssets().openFd(filename);
        FileInputStream fis = new FileInputStream(fd.getFileDescriptor());
        FileChannel channel = fis.getChannel();
        return channel.map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getDeclaredLength());
    }
}
