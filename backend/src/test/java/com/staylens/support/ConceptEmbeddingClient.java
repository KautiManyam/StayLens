package com.staylens.support;

import com.staylens.ai.EmbeddingClient;
import com.staylens.ai.FakeEmbeddingClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A tiny "semantic" test embedder: words belonging to the same concept (e.g. noisy / loud /
 * traffic / sounds) all push the same dimension, so paraphrases with no shared lexeme still end up
 * close in cosine distance. Other words fall back to the hash-based FakeEmbeddingClient at low
 * weight. Deterministic and offline.
 */
public class ConceptEmbeddingClient implements EmbeddingClient {

    static final Map<String, Set<String>> CONCEPTS = Map.of(
            "noise", Set.of("noisy", "noise", "loud", "traffic", "sounds", "sound", "honking", "sirens"),
            "quiet", Set.of("quiet", "peaceful", "silent", "tranquil", "calm", "serene"),
            "wifi", Set.of("wifi", "internet", "connection", "bandwidth", "mbps", "streaming"),
            "hottub", Set.of("hot", "tub", "jacuzzi", "spa", "soak"),
            "parking", Set.of("parking", "driveway", "garage", "park", "car"),
            "dog", Set.of("dog", "dogs", "pet", "pets", "puppy", "fenced"),
            "walk", Set.of("walk", "walkable", "walking", "stroll", "downtown", "restaurants"));

    private final FakeEmbeddingClient hash = new FakeEmbeddingClient(1536);
    private final List<String> conceptOrder = CONCEPTS.keySet().stream().sorted().toList();

    @Override
    public EmbeddingBatch embed(List<String> inputs) {
        List<float[]> out = new ArrayList<>();
        for (String text : inputs) out.add(vector(text));
        return new EmbeddingBatch(out, inputs.size());
    }

    @Override
    public int dimensions() {
        return 1536;
    }

    private float[] vector(String text) {
        float[] v = hash.vectorFor(text);
        for (int i = 0; i < v.length; i++) v[i] *= 0.15f;  // background noise only
        for (String w : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            for (int c = 0; c < conceptOrder.size(); c++) {
                if (CONCEPTS.get(conceptOrder.get(c)).contains(w)) v[c] += 1f;
            }
        }
        return FakeEmbeddingClient.normalise(v);
    }
}
