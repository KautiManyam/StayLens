package com.staylens;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "openai.api-key=")
@Import(TestcontainersConfig.class)
class ApplicationBootTest {

    @Autowired TestRestTemplate rest;
    @Autowired JdbcClient jdbc;

    @Test
    void healthEndpointReturnsOk() {
        @SuppressWarnings("unchecked")
        Map<String, String> body = rest.getForObject("/api/health", Map.class);
        assertThat(body).containsEntry("status", "ok");
    }

    @Test
    void flywayAppliedSchemaWithPgvector() {
        Integer tables = jdbc.sql("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_name IN ('listings','reviews','ask_log')""")
                .query(Integer.class).single();
        assertThat(tables).isEqualTo(3);
        String ext = jdbc.sql("SELECT extname FROM pg_extension WHERE extname = 'vector'")
                .query(String.class).single();
        assertThat(ext).isEqualTo("vector");
    }
}
