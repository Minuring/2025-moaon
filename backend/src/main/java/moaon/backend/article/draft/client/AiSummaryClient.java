package moaon.backend.article.draft.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.global.util.JsonExtractor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class AiSummaryClient {

    private static final int MAX_TOKENS = 1000;
    private static final double TEMPERATURE = 0.0;
    private static final URI OPEN_ROUTER_URI = URI.create("https://openrouter.ai/api/v1/chat/completions");

    private final String apiKey;
    private final HttpClient httpClient;
    private final long readTimeoutMillis;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AiSummaryClient(
            @Value("${gpt.api-key}") String apiKey,
            @Qualifier("aiSummaryHttpClient") HttpClient client,
            @Value("${gpt.read-timeout-millis}") long readTimeoutMillis
    ) {
        this.apiKey = apiKey;
        this.httpClient = client;
        this.readTimeoutMillis = readTimeoutMillis;
    }

    public String complete(String systemPrompt, String userContent, String model) {
        try {
            String requestBody = createRequestBody(model, systemPrompt, userContent);
            HttpRequest request = createHttpRequest(requestBody);
            HttpResponse<String> response = httpClient.send(request, BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(JsonExtractor.extractJsonObject(response.body()));
            checkStatusCode(response.statusCode(), root.path("error"));

            return root.path("choices").get(0).path("message").path("content").asText();

        } catch (IOException | InterruptedException e) {
            log.error("AI 요약 API 연결에서 실패했습니다.", e);
            throw new CustomException(ErrorCode.ARTICLE_CRAWL_FAILED, e);
        }
    }

    private String createRequestBody(String model, String systemPrompt, String userContent)
            throws JsonProcessingException {
        ArrayList<Object> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", userContent));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages);
        requestBody.put("temperature", TEMPERATURE);
        requestBody.put("max_tokens", MAX_TOKENS);
        requestBody.put("reasoning", Map.of("enabled", false));
        if (!model.endsWith(":free")) {
            requestBody.put("response_format", Map.of("type", "json_object"));
        }
        return objectMapper.writeValueAsString(requestBody);
    }

    private HttpRequest createHttpRequest(final String requestJson) {
        return HttpRequest.newBuilder()
                .uri(OPEN_ROUTER_URI)
                .timeout(Duration.ofMillis(readTimeoutMillis))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(BodyPublishers.ofString(requestJson))
                .build();
    }

    private void checkStatusCode(final int statusCode, final JsonNode errorNode) {
        if (statusCode == 429 || statusCode == 402) {
            throw new AiNoCostException();
        }

        if (statusCode < 200 || statusCode >= 300) {
            JsonNode codeNode = errorNode.path("code");
            JsonNode messageNode = errorNode.path("message");
            String message = messageNode.asText();
            throw new AiSummaryFailedException(codeNode.asInt(), message);
        }
    }
}
