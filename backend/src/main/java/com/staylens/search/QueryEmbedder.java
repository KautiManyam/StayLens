package com.staylens.search;

import com.staylens.ai.EmbeddingClient;
import com.staylens.config.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * Embeds search queries / questions, cached in Caffeine (1,000 entries, 1 h) so repeated queries
 * skip the OpenAI round trip. Returns the pgvector literal ready to bind with CAST(:qvec AS vector).
 */
@Component
public class QueryEmbedder {

    private final EmbeddingClient embeddings;

    public QueryEmbedder(EmbeddingClient embeddings) {
        this.embeddings = embeddings;
    }

    @Cacheable(cacheNames = CacheConfig.QUERY_EMBEDDINGS, key = "#text.strip()")
    public String embedLiteral(String text) {
        return Vectors.literal(embeddings.embed(text.strip()));
    }
}
