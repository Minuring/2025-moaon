package moaon.backend.article.draft.analysis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpRequest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

class AiSummaryClientTest {

    private final HttpClient httpClient = Mockito.mock(HttpClient.class);
    private final AiSummaryClient aiSummaryClient = new AiSummaryClient("api-key", httpClient, 5000L);

    @Test
    @DisplayName("OpenRouter 응답에서 choices[0].message.content 텍스트를 반환한다.")
    void complete_returnsMessageContent() throws IOException, InterruptedException {
        // given
        HttpResponse<String> mockedHttpResponse = Mockito.mock(HttpResponse.class);
        doReturn(200).when(mockedHttpResponse).statusCode();
        doReturn("""
                {"choices":[{"message":{"content":"{\\"summary\\":\\"요약\\"}"}}]}
                """).when(mockedHttpResponse).body();
        doReturn(mockedHttpResponse).when(httpClient).send(any(), any());

        // when
        String content = aiSummaryClient.complete("시스템 프롬프트", "본문", "llm-model");

        // then
        assertThat(content).isEqualTo("{\"summary\":\"요약\"}");
    }

    @Test
    @DisplayName("한국어 요약이 길어도 잘리지 않도록 요청의 max_tokens를 1000으로 보낸다.")
    void complete_requestsMaxTokens1000() throws Exception {
        // given
        HttpResponse<String> mockedHttpResponse = Mockito.mock(HttpResponse.class);
        doReturn(200).when(mockedHttpResponse).statusCode();
        doReturn("""
                {"choices":[{"message":{"content":"{}"}}]}
                """).when(mockedHttpResponse).body();
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        doReturn(mockedHttpResponse).when(httpClient).send(request.capture(), any());

        // when
        aiSummaryClient.complete("시스템 프롬프트", "본문", "llm-model");

        // then
        JsonNode body = new ObjectMapper().readTree(bodyOf(request.getValue()));
        assertThat(body.get("max_tokens").asInt()).isEqualTo(1000);
    }

    @Test
    @DisplayName("추론이 응답 토큰을 다 쓰지 않도록 요청에 reasoning.enabled=false를 보낸다.")
    void complete_disablesReasoning() throws Exception {
        // given
        HttpResponse<String> mockedHttpResponse = Mockito.mock(HttpResponse.class);
        doReturn(200).when(mockedHttpResponse).statusCode();
        doReturn("""
                {"choices":[{"message":{"content":"{}"}}]}
                """).when(mockedHttpResponse).body();
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        doReturn(mockedHttpResponse).when(httpClient).send(request.capture(), any());

        // when
        aiSummaryClient.complete("시스템 프롬프트", "본문", "llm-model");

        // then
        JsonNode body = new ObjectMapper().readTree(bodyOf(request.getValue()));
        assertThat(body.path("reasoning").path("enabled").asBoolean(true)).isFalse();
    }

    @Test
    @DisplayName("같은 글에 같은 분류가 나오도록 요청의 temperature를 0으로 보낸다.")
    void complete_requestsTemperatureZero() throws Exception {
        // given
        HttpResponse<String> mockedHttpResponse = Mockito.mock(HttpResponse.class);
        doReturn(200).when(mockedHttpResponse).statusCode();
        doReturn("""
                {"choices":[{"message":{"content":"{}"}}]}
                """).when(mockedHttpResponse).body();
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        doReturn(mockedHttpResponse).when(httpClient).send(request.capture(), any());

        // when
        aiSummaryClient.complete("시스템 프롬프트", "본문", "llm-model");

        // then
        JsonNode body = new ObjectMapper().readTree(bodyOf(request.getValue()));
        assertThat(body.get("temperature").asDouble()).isEqualTo(0.0);
    }

    private static String bodyOf(HttpRequest request) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompletableFuture<Void> done = new CompletableFuture<>();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer item) {
                byte[] chunk = new byte[item.remaining()];
                item.get(chunk);
                bytes.writeBytes(chunk);
            }

            @Override
            public void onError(Throwable throwable) {
                done.completeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                done.complete(null);
            }
        });
        done.get();
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
