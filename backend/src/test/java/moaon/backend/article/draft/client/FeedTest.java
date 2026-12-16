package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Optional;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FeedTest {

    @DisplayName("RSS에서 주소의 경로(/a-1)가 같은 글을 찾아 제목과 전문(content:encoded)을 돌려준다.")
    @Test
    void find_rss() throws MalformedURLException {
        // given
        Feed feed = feed("""
                <rss><channel>
                <item><title>다른 글</title><link>https://a.com/b-2</link><description>다른 본문</description></item>
                <item><title>무중단 배포</title><link>https://a.com/a-1?source=rss</link><description>요약</description>
                <content:encoded><![CDATA[<p>전문 첫 문단</p><p>둘째 문단</p>]]></content:encoded></item>
                </channel></rss>
                """);

        // when - then
        assertThat(feed.find(new URL("https://a.com/a-1")))
                .contains(new FinderCrawlResult("무중단 배포", "전문 첫 문단 둘째 문단"));
    }

    @DisplayName("Atom에서 글 주소(rel=alternate)로 글을 찾아 제목과 전문(content)을 돌려준다.")
    @Test
    void find_atom() throws MalformedURLException {
        // given
        Feed feed = feed("""
                <feed><entry><title>무중단 배포</title><link rel="self" href="https://a.com/feeds/1"/>
                <link rel="alternate" href="https://a.com/a-1"/><content type="html">&lt;p&gt;전문&lt;/p&gt;</content></entry></feed>
                """);

        // when - then
        assertThat(feed.find(new URL("https://a.com/a-1"))).contains(new FinderCrawlResult("무중단 배포", "전문"));
    }

    @DisplayName("같은 주소의 글이 없으면 빈 값을 돌려준다.")
    @Test
    void find_missing() throws MalformedURLException {
        // given
        Feed feed = feed("<rss><channel><item><link>https://a.com/b-2</link><description>다른 본문</description></item></channel></rss>");

        // when - then
        assertThat(feed.find(new URL("https://a.com/a-1"))).isEmpty();
    }

    @DisplayName("글 주소(link)가 비어 있는 글은 요청한 글과 같은 글로 보지 않는다.")
    @Test
    void find_blankLink() throws MalformedURLException {
        // given
        Feed feed = feed("<rss><channel><item><link></link><description>다른 본문</description></item></channel></rss>");

        // when - then
        assertThat(feed.find(new URL("https://a.com/a-1"))).isEmpty();
    }

    @DisplayName("페이지를 받을 수 없으면 관례로 쓰는 RSS 주소(/feed)를, 미디엄은 글쓴이별 RSS 주소(/feed/@user)를 쓴다.")
    @ParameterizedTest
    @CsvSource({
            "https://techblog.a.com/posts/a-1, https://techblog.a.com/feed",
            "https://medium.com/@user/a-1, https://medium.com/feed/@user",
            "https://medium.com/, https://medium.com/feed",
            "https://user.medium.com/a-1, https://user.medium.com/feed"
    })
    void conventionalUrl(String articleUrl, String expected) throws MalformedURLException {
        // when - then
        assertThat(Feed.conventionalUrl(new URL(articleUrl))).isEqualTo(new URL(expected));
    }

    @DisplayName("같은 글의 주소는 끝 슬래시·한글 인코딩·상대 주소·추적용 쿼리(utm_source, source)가 달라도 찾고, 글 번호 쿼리(p=10)가 다르면 찾지 않는다.")
    @ParameterizedTest
    @CsvSource({
            "https://a.com/x, https://a.com/x/, true",
            "https://a.com/%ED%95%9C, https://a.com/한, true",
            "https://a.com/%ed%95%9c, https://a.com/%ED%95%9C, true",
            "https://a.com/x, /x, true",
            "https://a.com/x?utm_source=b, https://a.com/x?source=rss, true",
            "https://a.com/?p=10, https://a.com/?p=10, true",
            "https://a.com/?p=10, https://a.com/?p=20, false"
    })
    void find_sameArticleUrl(String articleUrl, String feedLink, boolean expected) throws MalformedURLException {
        // given
        Feed feed = feed("<feed><entry><link href='%s'/><content>전문</content></entry></feed>".formatted(feedLink));

        // when
        Optional<FinderCrawlResult> article = feed.find(new URL(articleUrl));

        // then
        assertThat(article.isPresent()).isEqualTo(expected);
    }

    private Feed feed(String xml) {
        return new Feed(Jsoup.parse(xml, "https://a.com/feed", Parser.xmlParser()));
    }
}
