package com.staylens.ask;

import com.staylens.ai.AiException;
import com.staylens.ask.AskApi.AskResponse;
import com.staylens.ask.AskApi.Citation;
import com.staylens.ask.AskApi.CompareResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AskIntegrationTest extends AskTestBase {

    @Autowired TestRestTemplate rest;
    @Autowired CompareService compare;

    @BeforeEach
    void setUp() {
        seed();
    }

    @Test
    void citedAnswerResolvesLabelsToThisListingsReviews() {
        CHAT.replyAlways("""
                {"abstain": false, "answer": "Mostly quiet.", "claims": [
                  {"text": "Guests slept well", "citations": ["R1"]},
                  {"text": "Some weekend traffic noise", "citations": ["R1", "R2"]}]}""");
        AskResponse r = askService.ask(A, "Is it noisy at night?");

        assertThat(r.abstained()).isFalse();
        assertThat(r.answer()).isEqualTo("Mostly quiet.");
        assertThat(r.claims()).hasSize(2);
        assertThat(r.claims()).flatExtracting(AskApi.Claim::citations)
                .extracting(Citation::reviewId).allSatisfy(id -> assertThat(reviewIdsOf(A)).contains(id));
        assertThat(r.claims().getFirst().citations().getFirst().snippet()).isNotBlank();
        // The prompt contained only listing A's reviews, as numbered labels, never raw ids.
        String prompt = CHAT.prompts().getFirst();
        assertThat(prompt).contains("[R1]").doesNotContain("Loud street").doesNotContain("chickens");
        assertThat(prompt).doesNotContain("10001").doesNotContain("10005");

        Map<String, Object> logRow = jdbc.sql("SELECT abstained, cardinality(cited_ids) AS n FROM ask_log ORDER BY id DESC LIMIT 1")
                .query().singleRow();
        assertThat(logRow).containsEntry("abstained", false);
        assertThat(((Number) logRow.get("n")).intValue()).isBetween(1, 2);
    }

    @Test
    void hallucinatedCitationIsDroppedAndClaimWithoutCitationsRemoved() {
        CHAT.replyAlways("""
                {"abstain": false, "answer": "Quiet.", "claims": [
                  {"text": "Quiet at night", "citations": ["R1", "R9"]},
                  {"text": "Made-up claim", "citations": ["R9"]},
                  {"text": "Uncited claim", "citations": []}]}""");
        AskResponse r = askService.ask(A, "Is it quiet?");
        assertThat(r.claims()).extracting(AskApi.Claim::text).containsExactly("Quiet at night");
        assertThat(r.claims().getFirst().citations()).hasSize(1);
    }

    @Test
    void malformedJsonIsRetriedOnceThenAbstains() {
        CHAT.replyAlways("Sure! The place is quiet [R1].");
        AskResponse r = askService.ask(A, "Is it quiet?");
        assertThat(CHAT.calls()).isEqualTo(2);
        assertThat(r.abstained()).isTrue();
        assertThat(r.abstainReason()).isEqualTo(AskService.MODEL_ERROR);
        assertThat(r.claims()).isEmpty();
        assertThat(r.answer()).isNull();
    }

    @Test
    void malformedJsonThenValidJsonSucceedsOnRetry() {
        CHAT.replySequence("{not json", """
                {"abstain": false, "answer": "Quiet.", "claims": [{"text": "Quiet", "citations": ["R1"]}]}""");
        AskResponse r = askService.ask(A, "Is it quiet?");
        assertThat(CHAT.calls()).isEqualTo(2);
        assertThat(r.abstained()).isFalse();
    }

    @Test
    void modelAbstentionIsPassedThrough() {
        CHAT.replyAlways("{\"abstain\": true}");
        AskResponse r = askService.ask(A, "Is the street noisy?");
        assertThat(r.abstained()).isTrue();
        assertThat(r.abstainReason()).isEqualTo(AskService.MODEL_ABSTAINED);
    }

    @Test
    void irrelevantQuestionAbstainsWithoutCallingTheModel() {
        AskResponse r = askService.askTraced(A, "zebra xylophone quokka", 0.55).response();
        assertThat(r.abstained()).isTrue();
        assertThat(r.abstainReason()).isEqualTo(AskService.NO_RELEVANT_REVIEWS);
        assertThat(CHAT.calls()).isZero();
    }

    @Test
    void chatFailureBecomesAbstention() {
        CHAT.reply(p -> { throw new AiException("boom"); });
        AskResponse r = askService.ask(A, "Is it quiet?");
        assertThat(r.abstained()).isTrue();
        assertThat(r.abstainReason()).isEqualTo(AskService.MODEL_ERROR);
    }

    @Test
    void controlCharactersInQuestionAreHandled() {
        CHAT.replyAlways("{\"abstain\": true}");
        AskResponse r = askService.ask(A, "Is it \u0000quiet?\u0007");
        assertThat(r.question()).isEqualTo("Is it  quiet?");
    }

    @Test
    void restAskReturns404ForUnknownListingAnd400ForBlankQuestion() {
        var notFound = rest.postForEntity("/api/listings/424242/ask", Map.of("question", "quiet?"), String.class);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        var bad = rest.postForEntity("/api/listings/" + A + "/ask", Map.of("question", ""), String.class);
        assertThat(bad.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void restAskReturnsAnswer() {
        CHAT.replyAlways("""
                {"abstain": false, "answer": "Easy.", "claims": [{"text": "Private driveway", "citations": ["R1"]}]}""");
        var resp = rest.postForEntity("/api/listings/" + A + "/ask", Map.of("question", "How is the parking?"), AskResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().claims()).hasSize(1);
        assertThat(resp.getBody().listingName()).isEqualTo("Quiet loft");
    }

    @Test
    void compareRunsEachListingStrictlyScoped() {
        CHAT.replyAlways("""
                {"abstain": false, "answer": "Parking info.", "claims": [{"text": "Parking", "citations": ["R1","R2","R3"]}]}""");
        CompareResponse r = compare.compare(List.of(A, B, C), "How is the parking?");
        assertThat(r.results()).extracting(AskResponse::listingId).containsExactly(A, B, C);
        for (AskResponse each : r.results()) {
            assertThat(each.claims()).flatExtracting(AskApi.Claim::citations).extracting(Citation::reviewId)
                    .isNotEmpty()
                    .allSatisfy(id -> assertThat(reviewIdsOf(each.listingId())).contains(id));
        }
    }

    @Test
    void compareRejectsSingleListing() {
        var resp = rest.postForEntity("/api/compare", Map.of("listingIds", List.of(A), "question", "parking?"), String.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        var dupes = rest.postForEntity("/api/compare", Map.of("listingIds", List.of(A, A), "question", "parking?"), String.class);
        assertThat(dupes.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
