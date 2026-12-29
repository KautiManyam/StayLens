package com.staylens.ask;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Request/response records for /api/listings/{id}/ask and /api/compare. Mirrored in frontend/src/api.ts. */
public final class AskApi {

    private AskApi() {}

    public record AskRequest(@NotBlank @Size(max = 500) String question) {}

    public record AskResponse(
            @JsonSerialize(using = ToStringSerializer.class) long listingId,
            String listingName,
            String question,
            String answer,          // null when abstained
            List<Claim> claims,     // empty when abstained
            boolean abstained,
            String abstainReason,   // "no_relevant_reviews" | "model_abstained" | "no_supported_claims" | "model_error"; null otherwise
            long latencyMs) {}

    public record Claim(String text, List<Citation> citations) {}

    /** snippet is plain text (not HTML). */
    public record Citation(@JsonSerialize(using = ToStringSerializer.class) long reviewId, LocalDate date, String snippet) {}

    public record CompareRequest(
            @NotEmpty @Size(min = 2, max = 3) List<Long> listingIds,
            @NotBlank @Size(max = 500) String question) {}

    public record CompareResponse(String question, List<AskResponse> results, long latencyMs) {}
}
