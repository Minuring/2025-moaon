package moaon.backend.article.draft.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URL;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.crawl.FinderCrawlResult;
import moaon.backend.article.draft.crawl.TistoryContentFinder;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class AiSummarizerTest {

    private static final String CONTENT = "본문".repeat(50);
    private static final String USER_MESSAGE = "<article>\n제목: 제목\n\n" + CONTENT + "\n</article>";

    private final AiSummaryClient aiSummaryClient = Mockito.mock(AiSummaryClient.class);
    private final AiSummarizer summarizer = new AiSummarizer(
            aiSummaryClient, new ArticleAnalysisContract(), "google/gemini-2.5-flash");

    @DisplayName("본문이 빈 문자열이면 AI 요약 호출 없이 요약 결과가 없다.")
    @Test
    void emptyContent() {
        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", "");

        // then
        assertThat(summarization).isEmpty();
        verify(aiSummaryClient, never()).complete(any(), any(), any());
    }

    @DisplayName("본문이 100자 미만(99자)이면 내용을 지어낼 수 있으므로 AI 요약 호출 없이 요약 결과가 없다.")
    @Test
    void tooShortContent() {
        // given
        String shortContent = "가".repeat(99);

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", shortContent);

        // then
        assertThat(summarization).isEmpty();
        verify(aiSummaryClient, never()).complete(any(), any(), any());
    }

    @DisplayName("첫 응답의 topic이 허용 목록에 없으면(AUTOMATION) 한 번 더 호출해 두 번째 응답으로 채운다.")
    @Test
    void retryOnceWhenResponseIsInvalid() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn(
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD, AUTOMATION","techstacks":"docker"}
                        """,
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                        """
        );

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", CONTENT);

        // then
        assertThat(summarization).contains(new AiSummarization("요약", Sector.INFRA, List.of(Topic.CI_CD), List.of("docker")));
        verify(aiSummaryClient, times(2)).complete(any(), eq(USER_MESSAGE), any());
    }

    @DisplayName("다시 호출할 때는 직전 응답의 문제(topics에 허용되지 않은 값 AUTOMATION)를 시스템 프롬프트에 덧붙인다.")
    @Test
    void retryWithCorrectionPrompt() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn(
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD, AUTOMATION","techstacks":"docker"}
                        """,
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                        """
        );

        // when
        summarizer.summarize("제목", CONTENT);

        // then
        verify(aiSummaryClient).complete(
                argThat(prompt -> prompt.contains("topics에 허용되지 않은 값(AUTOMATION)")), eq(USER_MESSAGE), any());
    }

    @DisplayName("첫 응답에 sector가 빠져 있으면 형식을 지키라는 문장을 붙여 한 번 더 호출하고 두 번째 응답으로 채운다.")
    @Test
    void retryWhenFieldIsMissing() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn(
                """
                        {"summary":"요약","topics":"CI_CD","techstacks":"docker"}
                        """,
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                        """
        );

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", CONTENT);

        // then
        assertThat(summarization).contains(new AiSummarization("요약", Sector.INFRA, List.of(Topic.CI_CD), List.of("docker")));
        verify(aiSummaryClient).complete(argThat(prompt -> prompt.contains("지정한 JSON 형식")), eq(USER_MESSAGE), any());
    }

    @DisplayName("첫 호출이 서버 오류(500)로 실패하면 한 번 더 호출해 두 번째 응답으로 채운다.")
    @Test
    void retryWhenCallFails() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any()))
                .thenThrow(new AiSummaryFailedException(500, "server error"))
                .thenReturn("""
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                        """);

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", CONTENT);

        // then
        assertThat(summarization).contains(new AiSummarization("요약", Sector.INFRA, List.of(Topic.CI_CD), List.of("docker")));
    }

    @DisplayName("응답의 summary가 빈 문자열이면 다시 호출하지 않고 요약 결과가 없다.")
    @Test
    void emptySummary() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn("""
                {"summary":"","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                """);

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", CONTENT);

        // then
        assertThat(summarization).isEmpty();
        verify(aiSummaryClient, times(1)).complete(any(), eq(USER_MESSAGE), any());
    }

    @DisplayName("두 번 모두 응답이 잘못되면 요약 결과가 없다.")
    @Test
    void blankWhenRetryAlsoFails() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn("""
                {"summary":"요약","sector":"INFRA","topics":"AUTOMATION","techstacks":"docker"}
                """);

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", CONTENT);

        // then
        assertThat(summarization).isEmpty();
        verify(aiSummaryClient, times(2)).complete(any(), eq(USER_MESSAGE), any());
    }

    @DisplayName("비용 한도 초과(AiNoCostException)면 다시 호출하지 않고 요약 결과가 없다.")
    @Test
    void noRetryWhenNoCost() {
        // given
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenThrow(new AiNoCostException());

        // when
        Optional<AiSummarization> summarization = summarizer.summarize("제목", CONTENT);

        // then
        assertThat(summarization).isEmpty();
        verify(aiSummaryClient, times(1)).complete(any(), eq(USER_MESSAGE), any());
    }

    @Test
    @Disabled
    void summarize() throws Exception {
        // given
        URL normalLink = new URL("https://velog.io/@jackjack/DB-%EA%B5%AC%EC%A1%B0-%EB%B0%8F-%EC%84%A4%EA%B3%84-RDB-vs-NoSQL");
        FinderCrawlResult crawlResult = new TistoryContentFinder(1000L).crawl(normalLink);

        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        AiSummaryClient aiSummaryClient = new AiSummaryClient("api key here", httpClient, 5000L);
        AiSummarizer aiSummarizer = new AiSummarizer(aiSummaryClient, new ArticleAnalysisContract(), "google/gemini-2.5-flash");

        // when
        AiSummarization summarization = aiSummarizer.summarize(crawlResult.title(), crawlResult.content()).orElseThrow();

        // then
        assertAll(
                () -> assertThat(summarization.summary()).isNotEmpty(),
                () -> assertThat(summarization.summary().length()).isLessThanOrEqualTo(250),
                () -> assertThat(summarization.sector()).isInstanceOf(Sector.class),
                () -> assertThat(summarization.topics()).hasSizeBetween(1, 3),
                () -> assertThat(summarization.techStacks()).hasSizeBetween(1, 3)
        );
    }
}
