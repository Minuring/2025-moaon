package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmbeddedBodyTest {

    @DisplayName("화면을 그리는 데 쓰려고 JSON에 넣어 둔 HTML 문단의 글(요약, 본문)을 모두 돌려주고 스타일은 뺀다.")
    @Test
    void findAll() {
        // given
        String html = """
                <body><script type="application/json">{"posts": [{"summary": "<p>요약</p>",
                "html": "<p>본문 첫 문단</p><p>둘째 문단</p>"}], "css": "body { margin: 0; padding: 0; min-height: 10vh; }"}</script></body>
                """;

        // when - then
        assertThat(EmbeddedBody.findAll(Jsoup.parse(html))).containsExactlyInAnyOrder("요약", "본문 첫 문단 둘째 문단");
    }

    @DisplayName("JSON이 깨졌거나, HTML 문단(p)이 없거나(블로그 이름, 아이콘의 path), 문단에 글이 없으면(<p></p>) 빈 목록을 돌려준다.")
    @Test
    void findAll_withoutHtml() {
        // given
        String html = """
                <body><script type="application/json">{"깨진</script><script type="application/ld+json">{"name": "블로그", "bio": "<p></p>", "icon": "<svg><path d='M0 0'/></svg>"}</script></body>
                """;

        // when - then
        assertThat(EmbeddedBody.findAll(Jsoup.parse(html))).isEmpty();
    }
}
