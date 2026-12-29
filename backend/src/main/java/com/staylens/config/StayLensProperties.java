package com.staylens.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "staylens")
public record StayLensProperties(String corsOrigins, Ask ask) {

    public record Ask(int topK, double abstainDistance) {}
}
