package com.staylens.ai;

import java.util.List;

/** Turns text into embedding vectors. Implementations must return one vector per input, in order. */
public interface EmbeddingClient {

    EmbeddingBatch embed(List<String> inputs);

    default float[] embed(String input) {
        return embed(List.of(input)).vectors().getFirst();
    }

    int dimensions();

    record EmbeddingBatch(List<float[]> vectors, int totalTokens) {}
}
