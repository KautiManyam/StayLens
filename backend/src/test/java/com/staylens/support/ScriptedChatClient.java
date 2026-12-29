package com.staylens.support;

import com.staylens.ai.ChatClient;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/** A chat client whose replies are scripted per test. Captures every user prompt it receives. */
public class ScriptedChatClient implements ChatClient {

    private volatile Function<String, String> responder = prompt -> "{\"abstain\": true}";
    private final AtomicInteger calls = new AtomicInteger();
    private final List<String> prompts = new CopyOnWriteArrayList<>();

    @Override
    public String completeJson(String system, String user) {
        calls.incrementAndGet();
        prompts.add(user);
        return responder.apply(user);
    }

    public void reply(Function<String, String> responder) {
        this.responder = responder;
    }

    public void replyAlways(String json) {
        this.responder = p -> json;
    }

    /** Replies with each given string in turn (the last one repeats). */
    public void replySequence(String... replies) {
        AtomicInteger i = new AtomicInteger();
        this.responder = p -> replies[Math.min(i.getAndIncrement(), replies.length - 1)];
    }

    public void reset() {
        calls.set(0);
        prompts.clear();
        replyAlways("{\"abstain\": true}");
    }

    public int calls() {
        return calls.get();
    }

    public List<String> prompts() {
        return prompts;
    }
}
