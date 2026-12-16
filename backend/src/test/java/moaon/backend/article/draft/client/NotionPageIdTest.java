package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.MalformedURLException;
import java.net.URL;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NotionPageIdTest {

    @Test
    @DisplayName("경로 끝 32자를 페이지 ID(8-4-4-4-12)로 변환한다.")
    void extractPageId_fromPath() throws MalformedURLException {
        // given
        URL url = new URL("https://bini-team.notion.site/webpack-22dcb79c55d080e99ce5fc1a5d1d5a9b?pvs=4");

        // when
        String pageId = NotionContentFinder.extractPageId(url);

        // then
        assertThat(pageId).isEqualTo("22dcb79c-55d0-80e9-9ce5-fc1a5d1d5a9b");
    }

    @Test
    @DisplayName("데이터베이스에서 연 글 URL(?p=)은 경로가 아닌 p 파라미터를 페이지 ID로 쓴다.")
    void extractPageId_fromPeekParameter() throws MalformedURLException {
        // given
        URL url = new URL("https://sly-face-106.notion.site/5269de0e949b4a7fa5eb7351b69597a9"
                + "?p=476ded9bcf71495aa05b0e5364d1edb9&pm=s");

        // when
        String pageId = NotionContentFinder.extractPageId(url);

        // then
        assertThat(pageId).isEqualTo("476ded9b-cf71-495a-a05b-0e5364d1edb9");
    }

    @Test
    @DisplayName("URL 끝의 블록 위치(#abc)는 빼고 경로 끝 32자를 페이지 ID로 쓴다.")
    void extractPageId_ignoresFragment() throws MalformedURLException {
        // given
        URL url = new URL("https://bini-team.notion.site/webpack-22dcb79c55d080e99ce5fc1a5d1d5a9b#abc");

        // when
        String pageId = NotionContentFinder.extractPageId(url);

        // then
        assertThat(pageId).isEqualTo("22dcb79c-55d0-80e9-9ce5-fc1a5d1d5a9b");
    }

    @DisplayName("경로 끝에 페이지 ID가 없는 URL(첫 화면, /about, 32자가 넘는 소개 글 주소)은 링크를 찾을 수 없다는 예외를 던진다.")
    @ParameterizedTest
    @ValueSource(strings = {
            "https://bini-team.notion.site/",
            "https://bini-team.notion.site/about",
            "https://www.notion.com/blog/introducing-notion-calendar-for-everyone"
    })
    void extractPageId_withoutPageId(String url) {
        // when - then
        assertThatThrownBy(() -> NotionContentFinder.extractPageId(new URL(url)))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_URL_NOT_FOUND));
    }
}
