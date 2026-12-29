package com.staylens.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.staylens.ai.ChatClient;
import com.staylens.ai.OpenAiChatClient;
import com.staylens.config.OpenAiProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** LLM judges used only by the offline evaluation (never by the serving path). */
@Component
public class Judges {

    public static final String RELEVANCE_RUBRIC = """
            You grade how well ONE short-term rental listing matches a traveler's search query, using only
            the listing facts and guest review excerpts provided. Grades:
              2 = highly relevant: the listing clearly satisfies the query's main need, with explicit support
                  in the reviews or description (e.g. several guests confirm it, or the description states it
                  and no review contradicts it).
              1 = partially relevant: some evidence for part of the need, weak/indirect evidence, or mixed reports.
              0 = not relevant: no evidence for the need, or the evidence contradicts it.
            Judge the need, not word overlap. Do not assume features that are not evidenced.
            Return ONLY JSON: {"grade": 0|1|2, "reason": "<one short sentence>"}""";

    public static final String SUPPORT_RUBRIC = """
            You check whether cited guest reviews support a claim made about a rental listing.
            Be strict. Verdicts:
              "supported"   = the cited review text, read literally, states or directly implies the whole claim.
              "partial"     = the cited text supports only part of the claim, or the claim overgeneralises
                              (e.g. "most guests" from a single review).
              "unsupported" = the cited text does not support the claim, or contradicts it.
            Return ONLY JSON: {"verdict": "supported"|"partial"|"unsupported", "reason": "<one short sentence>"}""";

    private final OpenAiProperties base;
    private final String relevanceModel;
    private final String secondModel;
    private final String supportModel;

    public Judges(OpenAiProperties base,
                  @Value("${staylens.eval.relevance-judge-model:gpt-5.4-mini}") String relevanceModel,
                  @Value("${staylens.eval.second-judge-model:gpt-5.5}") String secondModel,
                  @Value("${staylens.eval.support-judge-model:gpt-5.5}") String supportModel) {
        this.base = base;
        this.relevanceModel = relevanceModel;
        this.secondModel = secondModel;
        this.supportModel = supportModel;
    }

    public String relevanceModel() { return relevanceModel; }
    public String secondModel() { return secondModel; }
    public String supportModel() { return supportModel; }

    public ChatClient client(String model) {
        if (!base.hasKey()) throw new IllegalStateException("OPENAI_API_KEY is required for the evaluation judges");
        return new OpenAiChatClient(new OpenAiProperties(base.apiKey(), base.baseUrl(), base.embeddingModel(),
                base.embeddingDimensions(), model, Math.max(base.timeoutSeconds(), 60)));
    }

    /** Calls the judge and parses one integer/string field; retries once on malformed output. */
    public static Optional<JsonNode> callJson(ChatClient chat, String system, String user) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                JsonNode n = EvalFiles.JSON.readTree(chat.completeJson(system, user));
                if (n != null && n.isObject()) return Optional.of(n);
            } catch (Exception ignored) {
                // retry once
            }
        }
        return Optional.empty();
    }
}
