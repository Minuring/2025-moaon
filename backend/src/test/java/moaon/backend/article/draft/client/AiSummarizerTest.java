package moaon.backend.article.draft.client;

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
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.member.Member;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class AiSummarizerTest {

    private static final String CONTENT = "본문".repeat(100);
    private static final String USER_MESSAGE = "<article>\n제목: 제목\n\n" + CONTENT + "\n</article>";

    private final AiSummaryClient aiSummaryClient = Mockito.mock(AiSummaryClient.class);
    private final AiSummarizer summarizer = new AiSummarizer(
            aiSummaryClient, new ArticleAnalysisContract(), "google/gemini-2.5-flash");

    @DisplayName("한 사용자가 하루 20번 초과 크롤링시 AI요약 없이 빈 summary를 반환한다.")
    @Test
    void crawlCountOver() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 20);

        // when
        AiSummarization summarization = summarizer.summarize("제목", CONTENT, member);

        // then
        assertThat(summarization.isBlank()).isTrue();
        verify(aiSummaryClient, never()).complete(any(), eq(USER_MESSAGE), any());
    }

    @DisplayName("본문이 빈 문자열이면 AI 요약 호출 없이 빈 summary를 반환한다.")
    @Test
    void emptyContent() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);

        // when
        AiSummarization summarization = summarizer.summarize("제목", "", member);

        // then
        assertThat(summarization.isBlank()).isTrue();
        verify(aiSummaryClient, never()).complete(any(), any(), any());
    }

    @DisplayName("본문이 200자 미만(199자)이면 내용을 지어낼 수 있으므로 AI 요약 호출 없이 빈 summary를 반환한다.")
    @Test
    void tooShortContent() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);
        String shortContent = "가".repeat(199);

        // when
        AiSummarization summarization = summarizer.summarize("제목", shortContent, member);

        // then
        assertThat(summarization.isBlank()).isTrue();
        verify(aiSummaryClient, never()).complete(any(), any(), any());
    }

    @DisplayName("첫 응답의 topic이 허용 목록에 없으면(AUTOMATION) 한 번 더 호출해 두 번째 응답으로 채운다.")
    @Test
    void retryOnceWhenResponseIsInvalid() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn(
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD, AUTOMATION","techstacks":"docker"}
                        """,
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                        """
        );

        // when
        AiSummarization summarization = summarizer.summarize("제목", CONTENT, member);

        // then
        assertThat(summarization).isEqualTo(new AiSummarization("요약", Sector.INFRA, List.of(Topic.CI_CD), List.of("docker")));
        verify(aiSummaryClient, times(2)).complete(any(), eq(USER_MESSAGE), any());
    }

    @DisplayName("다시 호출할 때는 직전 응답의 문제(topics에 허용되지 않은 값 AUTOMATION)를 시스템 프롬프트에 덧붙인다.")
    @Test
    void retryWithCorrectionPrompt() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn(
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD, AUTOMATION","techstacks":"docker"}
                        """,
                """
                        {"summary":"요약","sector":"INFRA","topics":"CI_CD","techstacks":"docker"}
                        """
        );

        // when
        summarizer.summarize("제목", CONTENT, member);

        // then
        verify(aiSummaryClient).complete(
                argThat(prompt -> prompt.contains("topics에 허용되지 않은 값(AUTOMATION)")), eq(USER_MESSAGE), any());
    }

    @DisplayName("두 번 모두 응답이 잘못되면 빈 summary를 반환한다.")
    @Test
    void blankWhenRetryAlsoFails() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenReturn("""
                {"summary":"요약","sector":"INFRA","topics":"AUTOMATION","techstacks":"docker"}
                """);

        // when
        AiSummarization summarization = summarizer.summarize("제목", CONTENT, member);

        // then
        assertThat(summarization.isBlank()).isTrue();
        verify(aiSummaryClient, times(2)).complete(any(), eq(USER_MESSAGE), any());
    }

    @DisplayName("비용 한도 초과(AiNoCostException)면 다시 호출하지 않고 빈 summary를 반환한다.")
    @Test
    void noRetryWhenNoCost() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);
        when(aiSummaryClient.complete(any(), eq(USER_MESSAGE), any())).thenThrow(new AiNoCostException());

        // when
        AiSummarization summarization = summarizer.summarize("제목", CONTENT, member);

        // then
        assertThat(summarization.isBlank()).isTrue();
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
        Member member = new Member(1L, "socialId", "abc@gmail.com", "poopo", 0);
        AiSummarization summarization = aiSummarizer.summarize(crawlResult.title(), crawlResult.content(), member);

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
