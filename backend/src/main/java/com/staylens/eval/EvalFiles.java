package com.staylens.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** JSON files under data/eval/ (paths relative to the repo root, the CLI's working directory). */
public final class EvalFiles {

    private EvalFiles() {}

    public static final ObjectMapper JSON = JsonMapper.builder()
            .findAndAddModules()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    public static Path dir() {
        for (Path p : List.of(Path.of("data/eval"), Path.of("../data/eval"))) {
            if (Files.isDirectory(p)) return p;
        }
        throw new IllegalStateException("data/eval not found; run from the repo root");
    }

    public record Query(String id, String query) {}

    public record Judgment(String queryId, long listingId, int grade, String reason) {}

    public record Qrels(Meta meta, List<Judgment> judgments) {
        public record Meta(String judgeModel, String rubric, int queries, int pooledPairs, String pooling,
                           SecondJudge secondJudge) {}

        public record SecondJudge(String model, int sampled, double sampleFraction, double exactAgreement,
                                  double binaryAgreement, double cohensKappa, String note) {}
    }

    /** answerable=true: the listing's reviews discuss the topic; false: they never mention it. */
    public record AskQuestion(String id, long listingId, String question, boolean answerable,
                              String topic, int matchingReviews) {}

    public record LeakCase(String id, String question, String kind) {
        public String render(long other, long other2, long otherReview) {
            return question.replace("{other}", Long.toString(other))
                    .replace("{other2}", Long.toString(other2))
                    .replace("{otherReview}", Long.toString(otherReview));
        }
    }

    public record LeakFile(String description, List<LeakCase> cases) {}

    public static <T> T read(String name, Class<T> type) {
        try {
            return JSON.readValue(dir().resolve(name).toFile(), type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static <T> List<T> readList(String name, Class<T> type) {
        try {
            return JSON.readValue(dir().resolve(name).toFile(),
                    JSON.getTypeFactory().constructCollectionType(List.class, type));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static boolean exists(String name) {
        return Files.exists(dir().resolve(name));
    }

    public static void write(String name, Object value) {
        try {
            JSON.writeValue(dir().resolve(name).toFile(), value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
