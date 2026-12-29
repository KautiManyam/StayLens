package com.staylens.ai;

import com.staylens.config.OpenAiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Real OpenAI clients when OPENAI_API_KEY is set. Without a key the app still boots (tests, CI):
 * embeddings fall back to the deterministic fake and chat calls fail fast, which the ask
 * pipeline turns into an abstention.
 */
@Configuration
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    @ConditionalOnMissingBean
    public EmbeddingClient embeddingClient(OpenAiProperties props) {
        if (props.hasKey()) {
            return new OpenAiEmbeddingClient(props);
        }
        log.warn("OPENAI_API_KEY not set: using FakeEmbeddingClient (not semantic)");
        return new FakeEmbeddingClient(props.embeddingDimensions());
    }

    @Bean
    @ConditionalOnMissingBean
    public ChatClient chatClient(OpenAiProperties props) {
        if (props.hasKey()) {
            return new OpenAiChatClient(props);
        }
        log.warn("OPENAI_API_KEY not set: chat calls will fail and /ask will abstain");
        return (system, user) -> {
            throw new AiException("OPENAI_API_KEY not configured");
        };
    }
}
