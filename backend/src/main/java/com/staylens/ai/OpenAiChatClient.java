package com.staylens.ai;

import com.staylens.config.OpenAiProperties;

import java.util.List;
import java.util.Map;

/** Chat Completions in JSON mode. */
public class OpenAiChatClient implements ChatClient {

    private final OpenAiHttp http;
    private final OpenAiProperties props;

    public OpenAiChatClient(OpenAiProperties props) {
        this.props = props;
        this.http = new OpenAiHttp(props);
    }

    @Override
    public String completeJson(String system, String user) {
        Map<String, Object> body = Map.of(
                "model", props.chatModel(),
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", user)));
        Response resp = http.post("/v1/chat/completions", body, Response.class);
        if (resp == null || resp.choices() == null || resp.choices().isEmpty()) {
            throw new AiException("empty chat response");
        }
        String content = resp.choices().getFirst().message().content();
        return content == null ? "" : content;
    }

    record Response(List<Choice> choices) {}

    record Choice(Message message) {}

    record Message(String content) {}
}
