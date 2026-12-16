package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PageBodyTest {

    private static final String INTRODUCTION = "크롤링한 글에서 본문만 추출하는 방법을 정리했다. ".repeat(10).strip();
    private static final String CONCLUSION = "실제 블로그 글로 확인했고, 빠진 문단은 없었다. ".repeat(10).strip();

    @DisplayName("본문 영역(articleBody)의 글만 추출하고 글 밖의 메뉴·이전 글·푸터는 뺀다.")
    @Test
    void text_articleBodyOnly() {
        // given
        String html = """
                <body><div class="menu">dal.log About</div>
                <article><h1>JPA</h1><div itemprop="articleBody"><p>%s</p><pre>int a = 1;</pre></div>
                <div>Next Post 다른 글</div></article>
                <div>Built with Gatsby</div></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " int a = 1;");
    }

    @DisplayName("본문 영역 안에 있는 목차(On This Page)·공유 버튼·댓글 안내는 뺀다.")
    @Test
    void text_withoutNoiseInsideBody() {
        // given
        String html = """
                <body><section itemprop="text">
                <aside><nav class="toc">On This Page 서론</nav></aside>
                <h2>서론</h2><p>%s</p>
                <button>Copy</button><div class="share">Twitter Facebook</div>
                <noscript>Please enable JavaScript to view the comments</noscript>
                </section></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("서론 " + INTRODUCTION);
    }

    @DisplayName("본문 표시가 없는 페이지는 글 문단이 있는 영역만 추출하고 메뉴(홈 소개)는 뺀다.")
    @Test
    void text_withoutMarkedArea() {
        // given
        String html = """
                <body><ul><li><a href="/">홈</a></li><li><a href="/about">소개</a></li></ul>
                <div><p>%s</p><p>%s</p></div></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " " + CONCLUSION);
    }

    @DisplayName("본문이 문단 요소(p) 없이 줄바꿈(br)으로만 나뉘어 있어도 추출한다.")
    @Test
    void text_lineBreaksOnly() {
        // given
        String html = """
                <body><ul><li><a href="/">홈</a></li><li><a href="/about">소개</a></li></ul>
                <div class="entry">%s<br><br>%s</div></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " " + CONCLUSION);
    }

    @DisplayName("본문 표시(prose)가 2개이면 하나만 고르지 않고 둘을 감싼 영역(article)을 추출한다.")
    @Test
    void text_severalMarkedAreas() {
        // given
        String html = """
                <body><article><div class="prose"><p>%s</p></div><pre>int a = 1;</pre>
                <div class="prose"><p>%s</p></div></article></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " int a = 1; " + CONCLUSION);
    }

    @DisplayName("페이지 글의 절반이 넘는 요소는 잡음 이름(share)이 붙어 있어도 지우지 않는다.")
    @Test
    void text_keepLargeElementNamedAsNoise() {
        // given
        String html = """
                <body><div>메뉴</div><article class="post share"><p>%s</p><p>%s</p></article></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " " + CONCLUSION);
    }

    @DisplayName("본문 표시가 없는 페이지의 코드 주석(class=comment)은 댓글로 보지 않고 남긴다.")
    @Test
    void text_keepCodeComment() {
        // given
        String html = """
                <body><div><p>%s</p><pre><code><span class="token comment">// 주석</span> int a;</code></pre><p>%s</p></div></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " // 주석 int a; " + CONCLUSION);
    }

    @DisplayName("글 문단이 없는 페이지는 페이지 전체 글(안내 문구)을 돌려준다.")
    @Test
    void text_withoutParagraphs() {
        // when
        String content = new PageBody(Jsoup.parse("<body><div>안내 문구</div></body>")).text();

        // then
        assertThat(content).isEqualTo("안내 문구");
    }

    @DisplayName("글쓴이가 본문에 넣은 강조 상자(aside)는 남기고 사이드바(sidebar__right)는 뺀다.")
    @Test
    void text_keepCalloutInBody() {
        // given
        String html = """
                <body><section itemprop="articleBody"><aside class="sidebar__right">On This Page</aside>
                <p>본문</p><aside>⚠️ distinct 필요</aside></section></body>
                """;

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("본문 ⚠️ distinct 필요");
    }

    @DisplayName("블로그 테마가 본문 영역 안에 넣은 공유 문구·태그·이전 글 버튼·글쓴이 소개는 뺀다.")
    @Test
    void text_withoutThemeFooters() {
        // given
        String html = """
                <body><div itemprop="articleBody"><p>본문</p>
                <div class="page-footer">Twitter Facebook # 백엔드</div>
                <div><span>Share:</span><a>Share the selected text</a></div>
                <div class="Footer__ArticleButtonContainer-sc-zqxmks-0">Next Post 다른 글</div>
                <div class="Bio__BioWrapper-sc-5v8ml6-0">@글쓴이</div></div></body>
                """;

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("본문");
    }

    @DisplayName("본문 표시(prose) 영역이 페이지 글의 50% 미만이면 건너뛰고 다음 영역(article)을 추출한다.")
    @Test
    void text_skipSmallMarkedArea() {
        // given
        String html = """
                <body><div class="prose"><p>짧은 소개</p></div>
                <article><p>본문의 첫 번째 긴 문단입니다.</p><p>본문의 두 번째 긴 문단입니다.</p></article></body>
                """;

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("본문의 첫 번째 긴 문단입니다. 본문의 두 번째 긴 문단입니다.");
    }

    @DisplayName("관련 글 카드만 article이고 본문은 main에 있으면 본문을 추출한다.")
    @Test
    void text_relatedCardsAreArticles() {
        // given
        String html = """
                <body><main><p>%s</p><p>%s</p></main>
                <div><article><a href="/2"><p>관련 글</p></a></article></div></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " " + CONCLUSION);
    }

    @DisplayName("template 요소 안에 들어 있는 본문도 추출한다.")
    @Test
    void text_bodyInsideTemplate() {
        // given
        String html = """
                <body><ul><li>메뉴</li></ul><article><template><div><p>템플릿 안의 본문 문단입니다.</p></div></template></article></body>
                """;

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("템플릿 안의 본문 문단입니다.");
    }

    @DisplayName("글 제목 영역(header)은 빼고 본문 구역(section) 안의 소제목(header)과 맺음말(footer)은 남긴다.")
    @Test
    void text_keepHeaderInSection() {
        // given
        String html = """
                <body><article><header>글 제목 2022-07-07</header>
                <section><header><h2>1. 소제목</h2></header><p>%s</p><footer>맺음말</footer></section></article></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("1. 소제목 " + INTRODUCTION + " 맺음말");
    }

    @DisplayName("페이지 전체가 form 안에 있어도 본문을 추출한다.")
    @Test
    void text_pageInsideForm() {
        // given
        String html = """
                <body><form><nav>메뉴</nav><article><p>본문</p></article></form></body>
                """;

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("본문");
    }

    @DisplayName("사용자 도메인 티스토리 글(contents_style)에서도 링크 카드와 더보기 버튼을 뺀다.")
    @Test
    void text_tistoryCustomDomain() {
        // given
        String html = """
                <body><div class="contents_style"><p>본문</p><a class="btn-toggle-moreless">더보기</a>
                <figure data-ke-type="opengraph"><p>다른 글</p></figure></div></body>
                """;

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo("본문");
    }

    @DisplayName("본문 표시가 없는 페이지에서 코드 블록(yarn version)이 12자로 짧아도 남긴다.")
    @Test
    void text_keepShortCodeBlock() {
        // given
        String html = """
                <body><div><p>%s</p><div class="gatsby-highlight"><pre><code>yarn version</code></pre></div><p>%s</p></div></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " yarn version " + CONCLUSION);
    }

    @DisplayName("추정한 영역이 페이지 글의 50% 미만이면 메뉴(nav)를 뺀 페이지 전체 글을 추출한다.")
    @Test
    void text_estimatedAreaTooSmall() {
        // given
        String html = """
                <body><nav>메뉴</nav><div><div><p>%s</p></div></div>
                <div><div><ul><li>%s</li></ul></div></div><div><div><ul><li>%s</li></ul></div></div></body>
                """.formatted(INTRODUCTION, CONCLUSION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " " + CONCLUSION + " " + CONCLUSION);
    }

    @DisplayName("코드 옆의 줄 번호(1, 2)는 빼고 코드(int a;)만 남긴다.")
    @Test
    void text_withoutLineNumbers() {
        // given
        String html = """
                <body><article><p>%s</p><table><tr><td class="gutter"><pre>1
                2</pre></td><td><pre>int a;</pre></td></tr></table>
                <pre><span class="number-line">1</span>int b;</pre></article></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " int a; int b;");
    }

    @DisplayName("주소가 그대로 보이는 링크(https://docs.spring.io/a)는 뺀다.")
    @Test
    void text_withoutUrlTextLink() {
        // given
        String html = """
                <body><article><p>%s</p><p>출처 <a href="#">https://docs.spring.io/a</a></p></article></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " 출처");
    }

    @DisplayName("줄 번호에 쓰는 클래스(gutter, linenos)라도 숫자가 아닌 글(여백 안의 본문, int a;)이 있으면 남긴다.")
    @Test
    void text_lineNumberClassWithText() {
        // given
        String html = """
                <body><article><p>%s</p><div class="gutter">여백 안의 본문</div><pre class="linenos">int a;</pre></article></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " 여백 안의 본문 int a;");
    }

    @DisplayName("글을 뜻하는 말과 본문을 뜻하는 말을 이은 이름(entry-content)이 붙은 영역을 본문으로 보고 글 정보(2026-12-16)는 뺀다.")
    @Test
    void text_bodyNamedByConvention() {
        // given
        String html = """
                <body><main><h1>제목</h1><p>2026-12-16</p><div class="entry-content"><p>%s</p></div><p>이전 글</p></main></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION);
    }

    @DisplayName("본문이 댓글과 월별 글 목록보다 짧아도(페이지 글의 50% 미만) 본문 표시가 있으면 본문만 추출한다.")
    @Test
    void text_bodyShorterThanComments() {
        // given
        String html = """
                <body><div class="post-body"><p>%s</p></div><ol class="commentlist"><li><p>%s</p></li><li><p>%s</p></li></ol>
                <ul><li>2026 (12)</li><li>2025 (30)</li></ul></body>
                """.formatted(INTRODUCTION, CONCLUSION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION);
    }

    @DisplayName("본문 영역 안에 있는 댓글(comments)·공유(sharedaddy)·관련 글(related-posts)·글쓴이 소개(author-box)는 뺀다.")
    @Test
    void text_commentsInsideBody() {
        // given
        String html = """
                <body><div class="entry-content"><p>%s</p><div class="sharedaddy">공유하기</div><div class="author-box">소개</div>
                <div id="related-posts">관련 글</div><div id="comments">댓글</div></div></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION);
    }

    @DisplayName("본문 이름이 겹쳐 있으면(post-content 안의 entry-content) 안쪽 영역을 본문으로 본다.")
    @Test
    void text_wrapperNamedLikeBody() {
        // given
        String html = """
                <body><div class="post-content"><p>분류: 자바</p><div class="entry-content"><p>%s</p></div><p>다음 글</p></div></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION);
    }

    @DisplayName("인기 글 목록(PopularPosts) 안에 본문 이름(post-body)이 붙은 다른 글이 있어도 본문만 추출한다.")
    @Test
    void text_popularPostsNamedLikeBody() {
        // given
        String html = """
                <body><div class="post-body"><p>%s</p><p>%s</p></div><div id="PopularPosts1"><div class="post-body">%s</div></div></body>
                """.formatted(INTRODUCTION, CONCLUSION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " " + CONCLUSION);
    }

    @DisplayName("본문 이름(post-content) 안에 Markdown 영역(markdown)이 있으면 안쪽만 추출하고 사이의 목차(TOC)는 뺀다.")
    @Test
    void text_markdownInsideBodyName() {
        // given
        String html = """
                <body><div class="post-content"><div><h3>TOC</h3><ul><li>들어가며</li></ul></div><div class="markdown"><p>%s</p></div></div></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION);
    }

    @DisplayName("글 정보(post-info)는 빼고 글쓴이가 쓴 안내 상자(info)는 남긴다.")
    @Test
    void text_infoBox() {
        // given
        String html = """
                <body><article><div class="post-info">5분 분량</div><p>%s</p><div class="info">주의할 점</div></article></body>
                """.formatted(INTRODUCTION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " 주의할 점");
    }

    @DisplayName("블로그 도구가 제목 글자로 id(menu)를 붙인 소제목은 잡음 이름과 같아도 남긴다.")
    @Test
    void text_headingIdNamedLikeNoise() {
        // given
        String html = """
                <body><article><p>%s</p><h2 id="menu">Menu</h2><p>%s</p></article></body>
                """.formatted(INTRODUCTION, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).isEqualTo(INTRODUCTION + " Menu " + CONCLUSION);
    }

    @DisplayName("본문을 추정할 때 언어 이름(swift)이 붙은 상자로 감싼 코드와 파일 경로(src/main/swift/...)가 붙고 줄마다 상자로 감싼 코드도 본문에 남긴다.")
    @Test
    void text_estimatedBodyWithBoxedCode() {
        // given
        String code = "let view = RidePointPickerView(mapPadding: MapPaddingSource())";
        String codeInLineBox = "let frames = value.insets.map { CoveredFrame(edge: $0.edge) }";
        String html = """
                <body><div><a href="/1">다른 글</a></div><div><p>%s</p>
                <div class="overflow-hidden"><div><div><span>swift</span></div><div><div><pre><code>%s</code></pre></div></div></div></div>
                <div class="overflow-hidden"><div><div><span>src/main/swift/com/example/map/RidePointPickerView.swift</span></div><div><div><pre><code><div><div>%s</div></div></code></pre></div></div></div></div>
                <p>%s</p></div></body>
                """.formatted(INTRODUCTION, code, codeInLineBox, CONCLUSION);

        // when
        String content = new PageBody(Jsoup.parse(html)).text();

        // then
        assertThat(content).contains(INTRODUCTION, code, codeInLineBox, CONCLUSION);
    }
}
