package com.staylens.ask;

import java.util.List;

/** The JSON the chat model must return, parsed strictly. */
public record ModelAnswer(boolean abstain, String answer, List<ModelClaim> claims) {

    public record ModelClaim(String text, List<String> citations) {}
}
