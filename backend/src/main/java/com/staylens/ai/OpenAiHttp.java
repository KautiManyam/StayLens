package com.staylens.ai;

import com.staylens.config.OpenAiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;

/** Shared RestClient + retry policy (exponential backoff on 429, 5xx and timeouts). */
final class OpenAiHttp {

    private static final Logger log = LoggerFactory.getLogger(OpenAiHttp.class);
    static final int MAX_ATTEMPTS = 5;

    private final RestClient restClient;

    OpenAiHttp(OpenAiProperties props) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(props.timeoutSeconds()));
        this.restClient = RestClient.builder()
                .baseUrl(props.baseUrl())
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + props.apiKey())
                .build();
    }

    <T> T post(String path, Object body, Class<T> type) {
        return withRetry(path, () -> restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(type));
    }

    static <T> T withRetry(String what, Supplier<T> call) {
        long backoffMs = 1_000;
        for (int attempt = 1; ; attempt++) {
            try {
                return call.get();
            } catch (RestClientResponseException e) {
                if (!isRetryable(e.getStatusCode()) || attempt >= MAX_ATTEMPTS) {
                    // Never log the request body: it may contain review text.
                    throw new AiException("OpenAI " + what + " failed with HTTP " + e.getStatusCode().value(), e);
                }
                log.warn("OpenAI {} returned {} (attempt {}/{}), backing off {} ms",
                        what, e.getStatusCode().value(), attempt, MAX_ATTEMPTS, backoffMs);
            } catch (ResourceAccessException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw new AiException("OpenAI " + what + " timed out", e);
                }
                log.warn("OpenAI {} I/O error (attempt {}/{}), backing off {} ms", what, attempt, MAX_ATTEMPTS, backoffMs);
            }
            sleep(backoffMs + (long) (Math.random() * 250));
            backoffMs = Math.min(backoffMs * 2, 30_000);
        }
    }

    static boolean isRetryable(HttpStatusCode status) {
        return status.value() == 429 || status.is5xxServerError();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new AiException("interrupted during backoff", ie);
        }
    }
}
