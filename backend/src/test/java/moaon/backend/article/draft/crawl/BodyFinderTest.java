package moaon.backend.article.draft.crawl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Map;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BodyFinderTest {

    private static final String ARTICLE_URL = "https://a.com/a-1";
    private static final String BODY = "화면을 자바스크립트로 그리는 글의 본문이다. ".repeat(20).strip();
    private static final String FEED = """
            <rss><channel><item><title>무중단 배포</title><link>https://a.com/a-1</link><description>&lt;p&gt;%s&lt;/p&gt;</description></item></channel></rss>
            """.formatted(BODY);

    @DisplayName("본문이 JSON에만 들어 있는 페이지(화면에는 메뉴뿐)는 JSON의 본문을 추출한다.")
    @Test
    void crawl_embeddedBody() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of(ARTICLE_URL, """
                <head><title>무중단 배포</title></head><body><p>메뉴</p>
                <script type="application/json">{"html": "<p>%s</p>"}</script></body>
                """.formatted(BODY)));

        // when - then
        assertThat(finder.crawl(new URL(ARTICLE_URL))).isEqualTo(new FinderCrawlResult("무중단 배포", BODY));
    }

    @DisplayName("페이지에 본문이 없으면(불러오는 중) 페이지가 알려 준 RSS(https://a.com/rss.xml)에서 본문을 추출한다.")
    @Test
    void crawl_feedOfPage() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of(
                ARTICLE_URL, """
                        <head><title>무중단 배포</title><link rel="alternate" type="application/rss+xml" href="https://a.com/rss.xml"></head>
                        <body><p>불러오는 중</p></body>
                        """,
                "https://a.com/rss.xml", FEED));

        // when - then
        assertThat(finder.crawl(new URL(ARTICLE_URL))).isEqualTo(new FinderCrawlResult("무중단 배포", BODY));
    }

    @DisplayName("짧은 글(공지 한 줄)은 RSS의 본문도 같으면 페이지의 본문을 그대로 쓴다.")
    @Test
    void crawl_shortArticle() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of(
                ARTICLE_URL, """
                        <head><title>공지</title><link rel="alternate" type="application/rss+xml" href="https://a.com/rss.xml"></head>
                        <body><article><p>공지 한 줄</p></article></body>
                        """,
                "https://a.com/rss.xml", "<rss><channel><item><link>https://a.com/a-1</link><description>공지 한 줄</description></item></channel></rss>"));

        // when - then
        assertThat(finder.crawl(new URL(ARTICLE_URL))).isEqualTo(new FinderCrawlResult("공지", "공지 한 줄"));
    }

    @DisplayName("페이지를 403으로 막은 블로그는 공개된 RSS(https://a.com/feed)에서 제목과 본문을 추출한다.")
    @Test
    void crawl_forbiddenPage() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of("https://a.com/feed", FEED));

        // when - then
        assertThat(finder.crawl(new URL(ARTICLE_URL))).isEqualTo(new FinderCrawlResult("무중단 배포", BODY));
    }

    @DisplayName("페이지가 403이고 RSS에도 글이 없으면 접근 권한이 없다는 예외를 던진다.")
    @Test
    void crawl_forbiddenPageWithoutFeed() {
        // given
        BodyFinder finder = finderServing(Map.of());

        // when - then
        assertThatThrownBy(() -> finder.crawl(new URL(ARTICLE_URL)))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_URL_FORBIDDEN));
    }

    @DisplayName("다른 주소로 옮겼다는 안내 페이지(Redirecting)는 옮긴 주소(https://b.com/a-1)의 본문을 추출한다.")
    @Test
    void crawl_movedPage() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of(
                ARTICLE_URL, """
                        <head><meta http-equiv="refresh" content="0; url=https://b.com/a-1"></head><body>Redirecting</body>
                        """,
                "https://b.com/a-1", "<head><title>무중단 배포</title></head><body><article><p>%s</p></article></body>".formatted(BODY)));

        // when - then
        assertThat(finder.crawl(new URL(ARTICLE_URL))).isEqualTo(new FinderCrawlResult("무중단 배포", BODY));
    }

    @DisplayName("다른 주소(https://b.com/old/a-1)로 리다이렉트된 안내 페이지의 상대 주소(../a-1)는 리다이렉트된 주소를 기준으로 따라간다.")
    @Test
    void crawl_movedPageAfterRedirect() throws MalformedURLException {
        // given
        BodyFinder finder = new BodyFinder(1000) {
            @Override
            WebPage fetch(URL url) {
                if (url.toString().equals("https://a.com/a-1")) {
                    return new WebPage(200, Jsoup.parse(
                            "<head><meta http-equiv='refresh' content='0; url=../a-1'></head>", "https://b.com/old/a-1"));
                }
                return new WebPage(200, Jsoup.parse("<body><p>" + url + " 의 본문</p></body>", url.toString()));
            }
        };

        // when
        FinderCrawlResult result = finder.crawl(new URL("https://a.com/a-1"));

        // then
        assertThat(result.content()).isEqualTo("https://b.com/a-1 의 본문");
    }

    @DisplayName("짧은 글(공지 한 줄)의 본문이 화면과 JSON에 모두 있으면 JSON에 함께 있는 긴 관련 글로 바꾸지 않는다.")
    @Test
    void crawl_relatedArticleInJson() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of(ARTICLE_URL, """
                <head><title>공지</title></head><body><article><p>공지 한 줄</p></article>
                <script type="application/json">{"html": "<p>공지 한 줄</p>", "related": [{"html": "<p>%s</p>"}]}</script></body>
                """.formatted(BODY)));

        // when
        FinderCrawlResult result = finder.crawl(new URL(ARTICLE_URL));

        // then
        assertThat(result).isEqualTo(new FinderCrawlResult("공지", "공지 한 줄"));
    }

    @DisplayName("페이지가 알려 준 RSS 주소가 잘못되어도(feed:https://a.com) 페이지에서 찾은 본문을 돌려준다.")
    @Test
    void crawl_malformedFeedUrl() throws MalformedURLException {
        // given
        BodyFinder finder = finderServing(Map.of(ARTICLE_URL, """
                <head><title>공지</title><link rel="alternate" type="application/rss+xml" href="feed:https://a.com"></head>
                <body><article><p>공지 한 줄</p></article></body>
                """));

        // when
        FinderCrawlResult result = finder.crawl(new URL(ARTICLE_URL));

        // then
        assertThat(result).isEqualTo(new FinderCrawlResult("공지", "공지 한 줄"));
    }

    @DisplayName("페이지가 403이고 RSS에는 300자 미만의 안내 문구(Continue reading)만 있으면 접근 권한이 없다는 예외를 던진다.")
    @Test
    void crawl_forbiddenPageWithSummaryFeed() {
        // given
        BodyFinder finder = finderServing(Map.of("https://a.com/feed",
                "<rss><channel><item><link>https://a.com/a-1</link><description>Continue reading</description></item></channel></rss>"));

        // when - then
        assertThatThrownBy(() -> finder.crawl(new URL(ARTICLE_URL)))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_URL_FORBIDDEN));
    }

    /** 주소별로 정해 둔 내용을 돌려주고, 없는 주소는 403으로 응답한다. */
    private BodyFinder finderServing(Map<String, String> pages) {
        return new BodyFinder(1000) {
            @Override
            WebPage fetch(URL url) {
                String body = pages.get(url.toString());
                if (body == null) {
                    return new WebPage(403, new Document(url.toString()));
                }
                Parser parser = body.startsWith("<rss>") ? Parser.xmlParser() : Parser.htmlParser();
                return new WebPage(200, Jsoup.parse(body, url.toString(), parser));
            }
        };
    }
}
