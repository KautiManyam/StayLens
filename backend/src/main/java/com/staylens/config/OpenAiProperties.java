package com.staylens.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "openai")
public record OpenAiProperties(
        String apiKey,
        String baseUrl,
        String embeddingModel,
        int embeddingDimensions,
        String chatModel,
        int timeoutSeconds) {

    public boolean hasKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
