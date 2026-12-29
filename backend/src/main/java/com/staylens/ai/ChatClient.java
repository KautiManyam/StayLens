package com.staylens.ai;

/** A chat model that is asked to reply with a single JSON object. */
public interface ChatClient {

    /**
     * @param system trusted instructions
     * @param user   the user turn (may contain untrusted text)
     * @return the raw model text, expected (but not guaranteed) to be JSON
     */
    String completeJson(String system, String user);
}
