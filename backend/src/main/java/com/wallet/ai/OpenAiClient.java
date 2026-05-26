package com.wallet.ai;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiClient.class);

    private final WebClient client;
    private final String model;
    private final int timeoutSeconds;
    private final boolean enabled;

    public OpenAiClient(@Value("${app.openai.api-key:}") String apiKey,
                        @Value("${app.openai.model:gpt-4o-mini}") String model,
                        @Value("${app.openai.timeout-seconds:5}") int timeoutSeconds) {
        this.model = model;
        this.timeoutSeconds = timeoutSeconds;
        this.enabled = apiKey != null && !apiKey.isBlank();
        if (this.enabled) {
            this.client = WebClient.builder()
                    .baseUrl("https://api.openai.com/v1")
                    .defaultHeader("Authorization", "Bearer " + apiKey)
                    .defaultHeader("Content-Type", "application/json")
                    .codecs(c -> c.defaultCodecs().maxInMemorySize(1024 * 1024))
                    .build();
        } else {
            this.client = null;
            log.warn("OpenAI API key not configured — AI features will fall back");
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Calls chat completions. Returns the assistant's text content, or null on any failure / timeout.
     */
    public String chat(String systemPrompt, String userPrompt, boolean jsonMode) {
        if (!enabled) return null;
        try {
            Map<String, Object> body = Map.of(
                    "model", model,
                    "temperature", 0,
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userPrompt)
                    ),
                    "response_format", jsonMode ? Map.of("type", "json_object") : Map.of("type", "text")
            );
            JsonNode resp = client.post()
                    .uri("/chat/completions")
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();
            if (resp == null) return null;
            JsonNode choices = resp.get("choices");
            if (choices == null || !choices.isArray() || choices.isEmpty()) return null;
            JsonNode message = choices.get(0).get("message");
            if (message == null) return null;
            JsonNode content = message.get("content");
            return content == null ? null : content.asText();
        } catch (Exception e) {
            log.warn("OpenAI call failed: {}", e.getMessage());
            return null;
        }
    }
}
