package com.staylens.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.staylens.config.OpenAiProperties;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** POST /v1/embeddings, at most {@value #MAX_BATCH} inputs per request. */
public class OpenAiEmbeddingClient implements EmbeddingClient {

    public static final int MAX_BATCH = 100;

    private final OpenAiHttp http;
    private final OpenAiProperties props;

    public OpenAiEmbeddingClient(OpenAiProperties props) {
        this.props = props;
        this.http = new OpenAiHttp(props);
    }

    @Override
    public EmbeddingBatch embed(List<String> inputs) {
        List<float[]> vectors = new ArrayList<>(inputs.size());
        int tokens = 0;
        for (int start = 0; start < inputs.size(); start += MAX_BATCH) {
            List<String> chunk = inputs.subList(start, Math.min(start + MAX_BATCH, inputs.size()));
            Response resp = http.post("/v1/embeddings",
                    new Request(props.embeddingModel(), chunk, props.embeddingDimensions()), Response.class);
            if (resp == null || resp.data() == null || resp.data().size() != chunk.size()) {
                throw new AiException("embedding response size mismatch");
            }
            resp.data().stream()
                    .sorted(Comparator.comparingInt(Item::index))
                    .forEach(item -> vectors.add(item.embedding()));
            if (resp.usage() != null) {
                tokens += resp.usage().totalTokens();
            }
        }
        return new EmbeddingBatch(vectors, tokens);
    }

    @Override
    public int dimensions() {
        return props.embeddingDimensions();
    }

    record Request(String model, List<String> input, int dimensions) {}

    record Response(List<Item> data, Usage usage) {}

    record Item(int index, float[] embedding) {}

    record Usage(@JsonProperty("total_tokens") int totalTokens) {}
}
