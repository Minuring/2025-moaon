package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.MalformedURLException;
import java.net.URL;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TistoryPageContentTest {

    @DisplayName("본문 영역의 글만 추출하고 다른 사이트를 소개하는 링크 카드(ko.javascript.info)와 메뉴는 뺀다.")
    @Test
    void extractContent_withoutLinkCard() {
        // given
        String html = """
                <body><div>카테고리</div><div class="contents_style"><p>본문</p>
                <figure data-ke-type="opengraph"><a href="#"><div class="og-text"><p>스케줄링</p><p>ko.javascript.info</p></div></a></figure>
                <p>끝</p></div></body>
                """;

        // when
        String content = TistoryContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("본문 끝");
    }

    @DisplayName("접힌 글은 안의 글(접힌 내용)만 남기고 여는 버튼(더보기)과 종료된 동영상 안내는 뺀다.")
    @Test
    void extractContent_withoutMoreButtonAndDeadVideo() {
        // given
        String html = """
                <body><div class="contents_style"><div data-ke-type="moreLess"><a class="btn-toggle-moreless">더보기</a>
                <div class="moreless-content"><p>접힌 내용</p></div></div>
                <figure class="unsupported component-kakaotv">동영상 서비스가 종료되어 해당 콘텐츠를 재생할 수 없습니다.</figure></div></body>
                """;

        // when
        String content = TistoryContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("접힌 내용");
    }

    @DisplayName("주소가 그대로 보이는 링크(https://docs.spring.io/a)는 빼고 글로 된 링크(공식 문서)와 코드 안의 주소(http://localhost)는 남긴다.")
    @Test
    void extractContent_withoutUrlTextLink() {
        // given
        String html = """
                <body><div class="contents_style"><p>출처 <a href="#">https://docs.spring.io/a</a></p>
                <p><a href="#">공식 문서</a></p><pre><code>curl <a href="#">http://localhost</a></code></pre></div></body>
                """;

        // when
        String content = TistoryContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("출처 공식 문서 curl http://localhost");
    }

    @DisplayName("응답 상태가 500이면 오류 안내 페이지(일시적인 오류)를 본문으로 쓰지 않고 글을 찾을 수 없다는 예외를 던진다.")
    @Test
    void crawl_serverError() throws MalformedURLException {
        // given
        URL url = new URL("https://a.tistory.com/1");
        TistoryContentFinder finder = new TistoryContentFinder(5000L) {
            @Override
            WebPage fetch(URL url) {
                return new WebPage(500, Jsoup.parse("<body><p>일시적인 오류</p></body>"));
            }
        };

        // when - then
        assertThatThrownBy(() -> finder.crawl(url))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_NOT_FOUND));
    }
}
