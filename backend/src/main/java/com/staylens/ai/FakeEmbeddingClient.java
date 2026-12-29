package com.staylens.ai;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic, offline embeddings for tests (and for running without an API key).
 * Each lower-cased word is hashed into a few buckets of the vector; the result is L2-normalised,
 * so texts sharing words have a smaller cosine distance. Not semantic, but stable.
 */
public class FakeEmbeddingClient implements EmbeddingClient {

    private final int dims;

    public FakeEmbeddingClient(int dims) {
        this.dims = dims;
    }

    public FakeEmbeddingClient() {
        this(1536);
    }

    @Override
    public EmbeddingBatch embed(List<String> inputs) {
        List<float[]> out = new ArrayList<>(inputs.size());
        int tokens = 0;
        for (String text : inputs) {
            out.add(vectorFor(text));
            tokens += text.split("\\s+").length;
        }
        return new EmbeddingBatch(out, tokens);
    }

    @Override
    public int dimensions() {
        return dims;
    }

    public float[] vectorFor(String text) {
        float[] v = new float[dims];
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (word.isEmpty()) continue;
            long h = fnv1a(word);
            for (int k = 0; k < 3; k++) {
                int idx = (int) Math.floorMod(h >>> (k * 16), (long) dims);
                v[idx] += ((h >>> (48 + k)) & 1) == 0 ? 1f : -1f;
            }
        }
        return normalise(v);
    }

    public static float[] normalise(float[] v) {
        double norm = 0;
        for (float x : v) norm += x * x;
        if (norm == 0) {
            v[0] = 1f; // avoid a zero vector, which has undefined cosine distance
            return v;
        }
        float inv = (float) (1.0 / Math.sqrt(norm));
        for (int i = 0; i < v.length; i++) v[i] *= inv;
        return v;
    }

    private static long fnv1a(String s) {
        long h = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            h ^= b;
            h *= 0x100000001b3L;
        }
        return h;
    }
}
