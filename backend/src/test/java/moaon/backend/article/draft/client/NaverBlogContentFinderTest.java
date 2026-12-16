package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NaverBlogContentFinderTest {

    private final NaverBlogContentFinder finder = new NaverBlogContentFinder(5000L);

    @Test
    @DisplayName("blog.naver.com, m.blog.naver.com URL을 처리한다.")
    void canHandle() throws MalformedURLException {
        // when - then
        assertAll(
                () -> assertThat(finder.canHandle(new URL("https://blog.naver.com/dlaxodud2388/223233121093"))).isTrue(),
                () -> assertThat(finder.canHandle(new URL("https://m.blog.naver.com/dlaxodud2388/223233121093"))).isTrue()
        );
    }

    @Test
    @DisplayName("바깥 페이지(blog.naver.com/dlaxodud2388/223233121093)에 mainFrame iframe이 있으면 그 주소(/PostView.naver?...)의 절대 URL을 이어서 요청한다.")
    void crawl_followsMainFrame() throws MalformedURLException {
        // given
        List<String> requestedUrls = new ArrayList<>();
        NaverBlogContentFinder finder = finderServing(requestedUrls, Map.of(
                "https://blog.naver.com/dlaxodud2388/223233121093", """
                        <html><body>
                        <iframe id="mainFrame" name="mainFrame" src="/PostView.naver?blogId=dlaxodud2388&logNo=223233121093&redirect=Dlog"></iframe>
                        </body></html>
                        """,
                "https://blog.naver.com/PostView.naver?blogId=dlaxodud2388&logNo=223233121093&redirect=Dlog", """
                        <html><body><div class="se-main-container"><p>기술 회고</p></div></body></html>
                        """
        ));

        // when
        finder.crawl(new URL("https://blog.naver.com/dlaxodud2388/223233121093"));

        // then
        assertThat(requestedUrls).containsExactly(
                "https://blog.naver.com/dlaxodud2388/223233121093",
                "https://blog.naver.com/PostView.naver?blogId=dlaxodud2388&logNo=223233121093&redirect=Dlog");
    }

    @Test
    @DisplayName("mainFrame iframe이 없는 페이지(m.blog.naver.com/dlaxodud2388/223233121093)는 한 번만 요청해 그 페이지의 본문(기술 회고)을 추출한다.")
    void crawl_withoutMainFrame() throws MalformedURLException {
        // given
        List<String> requestedUrls = new ArrayList<>();
        NaverBlogContentFinder finder = finderServing(requestedUrls, Map.of(
                "https://m.blog.naver.com/dlaxodud2388/223233121093", """
                        <html><body><div class="se-main-container"><p>기술 회고</p></div></body></html>
                        """
        ));

        // when
        FinderCrawlResult result = finder.crawl(new URL("https://m.blog.naver.com/dlaxodud2388/223233121093"));

        // then
        assertAll(
                () -> assertThat(requestedUrls).containsExactly("https://m.blog.naver.com/dlaxodud2388/223233121093"),
                () -> assertThat(result.content()).isEqualTo("기술 회고")
        );
    }

    @Test
    @DisplayName("글 페이지에서 본문 영역(div.se-main-container)의 텍스트만 추출한다.")
    void extractContent() {
        // given
        Document postView = Jsoup.parse("""
                <html><body>
                <div class="blog-menu">카테고리 이웃추가</div>
                <div class="se-main-container"><p>우테코가 점차 끝나간다.</p><p>기술 회고</p></div>
                </body></html>
                """);

        // when
        String content = NaverBlogContentFinder.extractContent(postView);

        // then
        assertThat(content).isEqualTo("우테코가 점차 끝나간다. 기술 회고");
    }

    @DisplayName("본문 안의 링크 카드(engineering.ab180.co)와 이미지 넘기기 버튼(Next image)은 뺀다.")
    @Test
    void extractContent_withoutLinkCardAndButtons() {
        // given
        Document postView = Jsoup.parse("""
                <body><div class="se-main-container"><p>본문</p>
                <div class="se-component se-oglink">pnpm으로 넘어간 이유 engineering.ab180.co</div>
                <button>Next image</button></div></body>
                """);

        // when
        String content = NaverBlogContentFinder.extractContent(postView);

        // then
        assertThat(content).isEqualTo("본문");
    }

    private NaverBlogContentFinder finderServing(List<String> requestedUrls, Map<String, String> htmlByUrl) {
        return new NaverBlogContentFinder(5000L) {
            @Override
            Document fetch(URL url) {
                requestedUrls.add(url.toString());
                return Jsoup.parse(htmlByUrl.get(url.toString()));
            }
        };
    }

    @DisplayName("주소가 그대로 보이는 링크(https://yarnpkg.com/a)는 뺀다.")
    @Test
    void extractContent_withoutUrlTextLink() {
        // given
        String html = """
                <body><div class="se-main-container"><p>본문</p><p><a href="#">https://yarnpkg.com/a</a></p></div></body>
                """;

        // when
        String content = NaverBlogContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("본문");
    }

    @Test
    @DisplayName("옛 에디터로 쓴 글은 본문 영역(#postViewArea)의 글만 추출하고 블로그 메뉴(카테고리)는 뺀다.")
    void extractContent_oldEditor() {
        // given
        String html = """
                <body><div>카테고리</div><div id="postViewArea"><p>옛 에디터 본문</p></div></body>
                """;

        // when
        String content = NaverBlogContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("옛 에디터 본문");
    }

    @Test
    @DisplayName("스마트에디터 3으로 쓴 글은 본문 영역(.sect_dsc)의 글만 추출하고 제목 영역(se_viewer_head)과 링크 카드(se_og_box)는 뺀다.")
    void extractContent_smartEditor3() {
        // given
        String html = """
                <body><div class="se_doc_viewer"><div class="se_viewer_head"><div class="se_component_wrap">제목</div></div>
                <div class="se_component_wrap sect_dsc"><p>본문</p><a class="se_og_box">naver.com</a></div></div></body>
                """;

        // when
        String content = NaverBlogContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("본문");
    }
}
