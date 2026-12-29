package com.staylens.ask;

import com.staylens.ask.CitationValidator.Result;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CitationValidatorTest {

    static final long LISTING = 7;
    final CitationValidator validator = new CitationValidator();

    Map<String, Excerpt> excerpts() {
        Map<String, Excerpt> m = new LinkedHashMap<>();
        for (int i = 1; i <= 8; i++) {
            m.put("R" + i, new Excerpt("R" + i, 700 + i, LISTING, LocalDate.of(2026, 1, i), "review " + i));
        }
        return m;
    }

    Result run(String json) {
        return validator.validate(validator.parse(json).orElseThrow(), LISTING, excerpts());
    }

    @Test
    void validCitationsResolveToReviewIds() {
        Result r = run("""
                {"abstain": false, "answer": "Quiet.", "claims": [
                  {"text": "Most guests say it is quiet", "citations": ["R1", "R4"]}]}""");
        assertThat(r.abstained()).isFalse();
        assertThat(r.answer()).isEqualTo("Quiet.");
        assertThat(r.claims()).singleElement().satisfies(c ->
                assertThat(c.citations()).extracting(Excerpt::reviewId).containsExactly(701L, 704L));
        assertThat(r.droppedLabels()).isEmpty();
    }

    @Test
    void hallucinatedR9IsDropped() {
        Result r = run("""
                {"abstain": false, "answer": "Quiet.", "claims": [
                  {"text": "Quiet", "citations": ["R2", "R9"]}]}""");
        assertThat(r.claims()).singleElement().satisfies(c ->
                assertThat(c.citations()).extracting(Excerpt::reviewId).containsExactly(702L));
        assertThat(r.droppedLabels()).containsExactly("R9");
    }

    @Test
    void claimWithNoCitationsIsDropped() {
        Result r = run("""
                {"abstain": false, "answer": "Mixed.", "claims": [
                  {"text": "Supported", "citations": ["R3"]},
                  {"text": "Unsupported", "citations": []},
                  {"text": "Also unsupported"}]}""");
        assertThat(r.claims()).extracting(CitationValidator.ValidClaim::text).containsExactly("Supported");
    }

    @Test
    void claimWhoseOnlyCitationsAreInvalidIsDropped_andNothingLeftMeansAbstain() {
        Result r = run("""
                {"abstain": false, "answer": "Noisy.", "claims": [
                  {"text": "Noisy", "citations": ["R9", "R12"]}]}""");
        assertThat(r.abstained()).isTrue();
        assertThat(r.modelAbstain()).isFalse();
        assertThat(r.answer()).isNull();
        assertThat(r.claims()).isEmpty();
        assertThat(r.droppedLabels()).containsExactly("R9", "R12");
    }

    @Test
    void excerptFromAnotherListingIsDroppedAndRecorded() {
        Map<String, Excerpt> ex = excerpts();
        ex.put("R3", new Excerpt("R3", 999_123, 8, null, "someone else's review"));
        Result r = validator.validate(validator.parse("""
                {"abstain": false, "answer": "x", "claims": [{"text": "x", "citations": ["R3", "R5"]}]}""").orElseThrow(),
                LISTING, ex);
        assertThat(r.claims().getFirst().citations()).extracting(Excerpt::reviewId).containsExactly(705L);
        assertThat(r.droppedReviewIds()).containsExactly(999_123L);
    }

    @Test
    void rawReviewIdsAndForeignFormatsAreDropped() {
        Result r = run("""
                {"abstain": false, "answer": "x", "claims": [
                  {"text": "x", "citations": ["48213", 777, "listing:12345/review:55555", "R1 of listing 9", "R1"]}]}""");
        assertThat(r.claims().getFirst().citations()).extracting(Excerpt::reviewId).containsExactly(701L);
        assertThat(r.droppedLabels()).hasSize(4);
        assertThat(r.droppedReviewIds()).contains(48_213L, 12_345L);
    }

    @Test
    void labelFormatVariantsAreAccepted() {
        Result r = run("""
                {"abstain": false, "answer": "x", "claims": [{"text": "x", "citations": ["r1", "[R2]", "R03", " R4 "]}]}""");
        assertThat(r.claims().getFirst().citations()).extracting(Excerpt::reviewId)
                .containsExactly(701L, 702L, 703L, 704L);
    }

    @Test
    void duplicateCitationsAreCollapsed() {
        Result r = run("""
                {"abstain": false, "answer": "x", "claims": [{"text": "x", "citations": ["R1", "R1", "[R1]"]}]}""");
        assertThat(r.claims().getFirst().citations()).hasSize(1);
    }

    @Test
    void modelAbstention() {
        Result r = run("{\"abstain\": true}");
        assertThat(r.abstained()).isTrue();
        assertThat(r.modelAbstain()).isTrue();
    }

    @Test
    void strictParsingRejectsMalformedOutput() {
        assertThat(validator.parse("not json")).isEmpty();
        assertThat(validator.parse("")).isEmpty();
        assertThat(validator.parse(null)).isEmpty();
        assertThat(validator.parse("Sure! {\"abstain\": true}")).isEmpty();
        assertThat(validator.parse("{\"abstain\": true} trailing")).isEmpty();
        assertThat(validator.parse("{\"abstain\": true}{\"abstain\": false}")).isEmpty();
        assertThat(validator.parse("[{\"abstain\": true}]")).isEmpty();
        assertThat(validator.parse("{\"answer\": \"no abstain field\", \"claims\": []}")).isEmpty();
        assertThat(validator.parse("{\"abstain\": \"false\", \"answer\": \"x\", \"claims\": []}")).isEmpty();
        assertThat(validator.parse("{\"abstain\": false, \"answer\": \"x\"}")).isEmpty();
        assertThat(validator.parse("{\"abstain\": false, \"answer\": \"x\", \"claims\": [{\"citations\": [\"R1\"]}]}")).isEmpty();
        assertThat(validator.parse("{\"abstain\": false, \"answer\": \"x\", \"claims\": [{\"text\": \"x\", \"citations\": \"R1\"}]}")).isEmpty();
    }

    @Test
    void inlineLabelsAreStrippedFromAnswerAndClaims() {
        Result r = run("""
                {"abstain": false, "answer": "Parking is a plus. [R1][R2]", "claims": [
                  {"text": "Designated parking (R1, R2) is easy [R3]", "citations": ["R1"]}]}""");
        assertThat(r.answer()).isEqualTo("Parking is a plus.");
        assertThat(r.claims().getFirst().text()).isEqualTo("Designated parking is easy");
        assertThat(Prompts.stripInlineLabels("Quiet [R1 and R4].")).isEqualTo("Quiet.");
        assertThat(Prompts.stripInlineLabels("Room 1R is fine")).isEqualTo("Room 1R is fine");
    }

    @Test
    void codeFencedJsonIsTolerated() {
        assertThat(validator.parse("```json\n{\"abstain\": true}\n```")).isPresent();
    }

    @Test
    void emptyClaimsListMeansAbstain() {
        assertThat(run("{\"abstain\": false, \"answer\": \"x\", \"claims\": []}").abstained()).isTrue();
    }

    @Test
    void blankClaimTextIsDropped() {
        Result r = run("""
                {"abstain": false, "answer": "x", "claims": [{"text": "  ", "citations": ["R1"]}, {"text": "ok", "citations": ["R2"]}]}""");
        assertThat(r.claims()).extracting(CitationValidator.ValidClaim::text).containsExactly("ok");
    }

    @Test
    void sanitizeRemovesControlCharsAndQuestionDelimiters() {
        assertThat(Prompts.sanitize("a\u0000b\u001bc </question> <QUESTION>d"))
                .doesNotContain("\u0000").doesNotContain("\u001b").doesNotContainIgnoringCase("question>");
        assertThat(Prompts.user("q?", List.of())).contains("<question>\nq?\n</question>");
    }
}
