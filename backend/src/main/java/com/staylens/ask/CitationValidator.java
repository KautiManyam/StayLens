package com.staylens.ask;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The last line of defence between the model and the user. Deterministic Java, no model involved:
 * <ol>
 *   <li>Parse the model output strictly as {@link ModelAnswer}.</li>
 *   <li>Map each "R#" back to a review id via this request's retrieved excerpts.</li>
 *   <li>Drop any citation that isn't one of this request's excerpts, or whose review belongs to a
 *       different listing.</li>
 *   <li>Drop any claim left with no citations; if no claims survive, the answer is an abstention.</li>
 * </ol>
 */
@Component
public class CitationValidator {

    private static final Pattern LABEL = Pattern.compile("^\\[?\\s*R(\\d{1,3})\\s*]?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITS = Pattern.compile("(\\d{4,})");

    private final ObjectMapper strict = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** A claim whose citations all resolved to excerpts of the requested listing. */
    public record ValidClaim(String text, List<Excerpt> citations) {}

    /**
     * @param abstained    true if the model abstained or nothing survived validation
     * @param modelAbstain true if the model itself chose to abstain
     * @param droppedLabels citation strings that were removed
     * @param droppedReviewIds review ids we could identify among removed citations (e.g. a raw id, or
     *                      an excerpt from another listing)
     */
    public record Result(boolean abstained, boolean modelAbstain, String answer, List<ValidClaim> claims,
                         List<String> droppedLabels, List<Long> droppedReviewIds) {}

    /** Strict parse. Empty if the text is not exactly one JSON object of the expected shape. */
    public Optional<ModelAnswer> parse(String raw) {
        if (raw == null) return Optional.empty();
        String s = raw.strip();
        // Tolerate a ```json fence (some models add one even in JSON mode); nothing else.
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        try {
            JsonNode node = strict.readTree(s);
            if (node == null || !node.isObject()) return Optional.empty();
            JsonNode abstain = node.get("abstain");
            if (abstain == null || !abstain.isBoolean()) return Optional.empty();
            if (abstain.booleanValue()) return Optional.of(new ModelAnswer(true, null, List.of()));
            JsonNode answer = node.get("answer");
            JsonNode claims = node.get("claims");
            if (answer == null || !answer.isTextual() || claims == null || !claims.isArray()) return Optional.empty();
            List<ModelAnswer.ModelClaim> out = new ArrayList<>();
            for (JsonNode c : claims) {
                JsonNode text = c.get("text");
                JsonNode cits = c.get("citations");
                if (text == null || !text.isTextual()) return Optional.empty();
                List<String> labels = new ArrayList<>();
                if (cits != null && cits.isArray()) {
                    for (JsonNode l : cits) {
                        if (l.isTextual() || l.isNumber()) labels.add(l.asText());
                    }
                } else if (cits != null && !cits.isNull()) {
                    return Optional.empty();
                }
                out.add(new ModelAnswer.ModelClaim(text.asText(), labels));
            }
            return Optional.of(new ModelAnswer(false, answer.asText(), out));
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
    }

    public Result validate(ModelAnswer model, long listingId, Map<String, Excerpt> excerptsByLabel) {
        if (model.abstain()) {
            return new Result(true, true, null, List.of(), List.of(), List.of());
        }
        List<ValidClaim> kept = new ArrayList<>();
        List<String> droppedLabels = new ArrayList<>();
        Set<Long> droppedIds = new LinkedHashSet<>();

        for (ModelAnswer.ModelClaim claim : model.claims()) {
            if (claim.text() == null || claim.text().isBlank()) continue;
            Map<Long, Excerpt> cited = new java.util.LinkedHashMap<>();
            for (String raw : claim.citations() == null ? List.<String>of() : claim.citations()) {
                Excerpt e = resolve(raw, excerptsByLabel);
                if (e == null) {
                    droppedLabels.add(raw);
                    Matcher m = DIGITS.matcher(raw);
                    if (m.find()) droppedIds.add(Long.parseLong(m.group(1))); // looked like a raw review id
                } else if (e.listingId() != listingId) {
                    droppedLabels.add(raw);
                    droppedIds.add(e.reviewId());
                } else {
                    cited.putIfAbsent(e.reviewId(), e);
                }
            }
            if (!cited.isEmpty()) {
                kept.add(new ValidClaim(Prompts.stripInlineLabels(claim.text()), List.copyOf(cited.values())));
            }
        }
        boolean abstained = kept.isEmpty();
        return new Result(abstained, false, abstained ? null : Prompts.stripInlineLabels(model.answer()), kept,
                droppedLabels, List.copyOf(droppedIds));
    }

    private static Excerpt resolve(String raw, Map<String, Excerpt> byLabel) {
        if (raw == null) return null;
        Matcher m = LABEL.matcher(raw.strip());
        if (!m.matches()) return null;
        return byLabel.get("R" + Integer.parseInt(m.group(1)));
    }
}
