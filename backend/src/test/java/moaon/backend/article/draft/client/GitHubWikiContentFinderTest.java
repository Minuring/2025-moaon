package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.MalformedURLException;
import java.net.URL;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GitHubWikiContentFinderTest {

    private final GitHubWikiContentFinder finder = new GitHubWikiContentFinder(5000L);

    @DisplayName("GitHub 위키 URL(github.com·www.github.com·GitHub.com/owner/repo/wiki, wiki/페이지)만 처리하고 저장소 URL이나 다른 호스트는 처리하지 않는다.")
    @ParameterizedTest
    @CsvSource({
            "https://github.com/woowacourse-teams/2023-baton/wiki, true",
            "https://github.com/woowacourse-teams/2023-baton/wiki/팀-문화, true",
            "https://www.github.com/woowacourse-teams/2023-baton/wiki, true",
            "https://GitHub.com/woowacourse-teams/2023-baton/wiki, true",
            "https://WWW.GITHUB.COM/woowacourse-teams/2023-baton/wiki, true",
            "https://github.com/woowacourse-teams/2023-baton, false",
            "https://github.com/woowacourse-teams/2023-baton/blob/main/wiki/README.md, false",
            "https://gitlab.com/team/repo/wiki/page, false"
    })
    void canHandle(String url, boolean expected) throws MalformedURLException {
        // when
        boolean result = finder.canHandle(new URL(url));

        // then
        assertThat(result).isEqualTo(expected);
    }

    @DisplayName("위키 본문 영역(#wiki-body)의 글만 추출하고 GitHub 메뉴·사이드바(Sign in, Pages)는 뺀다.")
    @Test
    void extractContent_wikiBodyOnly() {
        // given
        Document page = Jsoup.parse("""
                <html><body>
                <header>Skip to content Navigation Menu Sign in</header>
                <div id="wiki-body"><div class="markdown-body"><h2>팀 문화</h2><p>데일리 스크럼은 10시에 시작한다.</p></div></div>
                <div class="wiki-rightbar">Pages 15 그라운드 룰 CI 환경 구축</div>
                </body></html>
                """);

        // when
        String content = GitHubWikiContentFinder.extractContent(page);

        // then
        assertThat(content).isEqualTo("팀 문화 데일리 스크럼은 10시에 시작한다.");
    }

    @DisplayName("본문이 이미지뿐이라 위키 본문 영역(#wiki-body)에 글이 없으면 사이드바 대신 빈 본문을 돌려준다.")
    @Test
    void extractContent_imageOnlyWikiBody() {
        // given
        Document page = Jsoup.parse("""
                <html><body>
                <div id="wiki-body"><div class="markdown-body"><img alt="image" src="https://example.com/a.png"></div></div>
                <div class="wiki-rightbar">Pages 15 그라운드 룰 CI 환경 구축</div>
                </body></html>
                """);

        // when
        String content = GitHubWikiContentFinder.extractContent(page);

        // then
        assertThat(content).isEmpty();
    }

    @DisplayName("GitHub 화면 구조가 바뀌어 위키 본문 영역(#wiki-body)이 없으면 페이지 전체 글(본문 글)을 돌려준다.")
    @Test
    void extractContent_withoutWikiBody() {
        // given
        Document page = Jsoup.parse("<html><body><p>본문 글</p></body></html>");

        // when
        String content = GitHubWikiContentFinder.extractContent(page);

        // then
        assertThat(content).isEqualTo("본문 글");
    }

    @DisplayName("위키 본문 영역 안에 있어도 모든 페이지에 공통으로 붙는 위키 푸터(teatime.pe.kr)는 뺀다.")
    @Test
    void extractContent_withoutWikiFooter() {
        // given
        Document page = Jsoup.parse("""
                <html><body><div id="wiki-body"><div class="markdown-body"><p>본문</p></div>
                <div id="wiki-footer" class="wiki-footer">teatime.pe.kr</div></div></body></html>
                """);

        // when
        String content = GitHubWikiContentFinder.extractContent(page);

        // then
        assertThat(content).isEqualTo("본문");
    }

    @DisplayName("주소가 그대로 보이는 링크(https://docs.github.com/a)는 뺀다.")
    @Test
    void extractContent_withoutUrlTextLink() {
        // given
        String html = """
                <body><div id="wiki-body"><p>본문</p><p><a href="#">https://docs.github.com/a</a></p></div></body>
                """;

        // when
        String content = GitHubWikiContentFinder.extractContent(Jsoup.parse(html));

        // then
        assertThat(content).isEqualTo("본문");
    }
}
