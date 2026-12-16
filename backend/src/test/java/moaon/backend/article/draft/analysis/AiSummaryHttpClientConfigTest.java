package moaon.backend.article.draft.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AiSummaryHttpClientConfigTest {

    @DisplayName("설정한 연결 timeout(1000)을 밀리초로 해석해 1초 연결 timeout을 가진 HttpClient를 만든다.")
    @Test
    void aiSummaryHttpClient_connectTimeoutInMillis() {
        // given
        AiSummaryHttpClientConfig config = new AiSummaryHttpClientConfig();

        // when
        HttpClient client = config.aiSummaryHttpClient(1000L);

        // then
        assertThat(client.connectTimeout()).contains(Duration.ofSeconds(1));
    }
}
