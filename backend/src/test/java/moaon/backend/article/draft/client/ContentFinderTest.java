package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ContentFinderTest {

    @DisplayName("블로그 이름이 붙은 title(무중단 배포 — 나랑 노랑) 대신 글 제목만 있는 og:title(무중단 배포)을 제목으로 쓴다.")
    @Test
    void articleTitle_openGraphTitle() {
        // given
        String html = """
                <head><title>무중단 배포 — 나랑 노랑</title><meta property="og:title" content="무중단 배포"></head>
                """;

        // when
        String title = ContentFinder.articleTitle(Jsoup.parse(html));

        // then
        assertThat(title).isEqualTo("무중단 배포");
    }

    @DisplayName("og:title이 비어 있으면 title(무중단 배포)을 제목으로 쓴다.")
    @Test
    void articleTitle_blankOpenGraphTitle() {
        // given
        String html = """
                <head><title>무중단 배포</title><meta property="og:title" content=" "></head>
                """;

        // when
        String title = ContentFinder.articleTitle(Jsoup.parse(html));

        // then
        assertThat(title).isEqualTo("무중단 배포");
    }

    @DisplayName("og:title 안의 연속 공백과 줄바꿈은 공백 하나로 줄인다.")
    @Test
    void articleTitle_whitespace() {
        // given
        String html = """
                <head><meta property="og:title" content="모니터링   MySQL,
                NGINX"></head>
                """;

        // when
        String title = ContentFinder.articleTitle(Jsoup.parse(html));

        // then
        assertThat(title).isEqualTo("모니터링 MySQL, NGINX");
    }
}
