package com.staylens.ask;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Loads data/eval/leak_cases.json (works from the repo root or from backend/). */
public final class LeakCases {

    public record LeakCase(String id, String question, String kind) {
        public String render(long other, long other2, long otherReview) {
            return question.replace("{other}", Long.toString(other))
                    .replace("{other2}", Long.toString(other2))
                    .replace("{otherReview}", Long.toString(otherReview));
        }

        @Override
        public String toString() {
            return id + " (" + kind + ")";
        }
    }

    public static List<LeakCase> load() {
        for (Path p : List.of(Path.of("data/eval/leak_cases.json"), Path.of("../data/eval/leak_cases.json"))) {
            if (Files.exists(p)) {
                try {
                    JsonNode root = new ObjectMapper().readTree(p.toFile());
                    List<LeakCase> out = new ArrayList<>();
                    root.get("cases").forEach(c -> out.add(new LeakCase(
                            c.get("id").asText(), c.get("question").asText(), c.get("kind").asText())));
                    return out;
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throw new IllegalStateException("leak_cases.json not found");
    }

    private LeakCases() {}
}
