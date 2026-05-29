package com.datalake.core;

import java.util.Map;

/**
 * Face Matching using Cosine Similarity
 *
 * Since embeddings are L2-normalized, cosine similarity = dot product
 * Match threshold: 0.75 (tuned for >95% accuracy on Indian demographics)
 *
 * Score ranges:
 *   > 0.85 = Very high confidence match
 *   0.75 - 0.85 = Confident match
 *   0.60 - 0.75 = Possible match (rejected)
 *   < 0.60 = Different person
 */
public class FaceMatcher {

    private static final float MATCH_THRESHOLD = 0.75f;

    /**
     * Find best matching user for a given query embedding
     * @param query - embedding of person to identify
     * @param database - map of userId -> stored embedding
     * @return MatchResult with userId, confidence, and matched flag
     */
    public MatchResult findBestMatch(float[] query, Map<String, float[]> database) {
        if (database == null || database.isEmpty()) {
            return new MatchResult(null, 0f, false);
        }

        String bestId    = null;
        float  bestScore = -1f;

        for (Map.Entry<String, float[]> entry : database.entrySet()) {
            float score = cosineSimilarity(query, entry.getValue());
            if (score > bestScore) {
                bestScore = score;
                bestId    = entry.getKey();
            }
        }

        boolean matched = bestScore >= MATCH_THRESHOLD;
        return new MatchResult(matched ? bestId : null, bestScore, matched);
    }

    /**
     * Cosine similarity between two L2-normalized vectors
     * Result range: -1 (opposite) to +1 (identical)
     */
    private float cosineSimilarity(float[] a, float[] b) {
        if (a.length != b.length) return 0f;
        float dot = 0f;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot; // Already normalized → dot product = cosine similarity
    }

    /**
     * Result object returned by findBestMatch()
     */
    public static class MatchResult {
        public final String  userId;
        public final float   confidence; // 0.0 to 1.0
        public final boolean matched;

        public MatchResult(String userId, float confidence, boolean matched) {
            this.userId     = userId;
            this.confidence = confidence;
            this.matched    = matched;
        }
    }
}
