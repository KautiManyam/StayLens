package com.staylens;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Boots the full context against a real pgvector Postgres (Testcontainers).
 * The OpenAI key is blanked so no test ever reaches the real API (except @Tag("live") tests,
 * which override it). The Testcontainers container is shared across test classes via Spring's
 * context cache as long as the configuration is identical.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "openai.api-key=")
@Import(TestcontainersConfig.class)
public @interface IntegrationTest {}
