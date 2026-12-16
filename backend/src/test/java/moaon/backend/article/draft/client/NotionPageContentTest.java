package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NotionPageContentTest {

    private static final String PAGE_ID = "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6";

    @DisplayName("굵게·링크·코드 서식이 붙은 글(webpack이란 / 모듈 번들러)은 서식 표시 없이 글자만 이어 붙인다.")
    @Test
    void extract_richTextWithoutAnnotations() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["webpack 설정"]]}, "content": ["b1"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["webpack이란 "], ["모듈 번들러", [["b"]]], ["입니다. "],
                    ["HtmlWebpackPlugin", [["a", "https://github.com/jantimon/html-webpack-plugin"], ["c"]]]
                  ]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("webpack이란 모듈 번들러입니다. HtmlWebpackPlugin");
    }

    @DisplayName("페이지 제목(webpack 설정)은 제목으로, 본문 블록은 응답 순서(두 번째, 첫 번째)가 아닌 페이지의 블록 순서(첫 번째, 두 번째)대로 줄을 나눠 잇는다.")
    @Test
    void extract_titleAndBlocksInPageOrder() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "b2": {"value": {"value": {"type": "text", "properties": {"title": [["두 번째"]]}}}},
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["webpack 설정"]]}, "content": ["b1", "b2"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [["첫 번째"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result).isEqualTo(new FinderCrawlResult("webpack 설정", "첫 번째\n두 번째"));
    }

    @DisplayName("목록·토글 안의 하위 블록(하위 항목)은 부모 블록(상위 항목) 바로 뒤에 잇고, 하위 페이지(다른 글)는 제목과 그 안의 블록 모두 넣지 않는다.")
    @Test
    void extract_nestedBlocksAndSubPages() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["list", "sub", "last"]}}},
                  "list": {"value": {"value": {"type": "bulleted_list", "properties": {"title": [["상위 항목"]]}, "content": ["child"]}}},
                  "child": {"value": {"value": {"type": "text", "properties": {"title": [["하위 항목"]]}}}},
                  "sub": {"value": {"value": {"type": "page", "properties": {"title": [["다른 글"]]}, "content": ["inner"]}}},
                  "inner": {"value": {"value": {"type": "text", "properties": {"title": [["다른 글 본문"]]}}}},
                  "last": {"value": {"value": {"type": "text", "properties": {"title": [["끝"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("상위 항목\n하위 항목\n끝");
    }

    @DisplayName("값이 한 번만 감싸진 예전 응답 형식(value)과 글이 없는 블록(구분선)도 처리한다.")
    @Test
    void extract_singleWrappedValueAndBlocksWithoutText() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["divider", "b1", "missing"]}},
                  "divider": {"value": {"type": "divider"}},
                  "b1": {"value": {"type": "text", "properties": {"title": [["줄바꿈\\n과 \\"따옴표\\""]]}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result).isEqualTo(new FinderCrawlResult("제목", "줄바꿈\n과 \"따옴표\""));
    }

    @DisplayName("응답에 블록 없이 버전 정보(__version__: 3)만 있으면 링크를 찾을 수 없다는 예외를 던진다.")
    @Test
    void extract_emptyRecordMap() {
        // given
        String response = """
                {"recordMap": {"__version__": 3}}
                """;

        // when - then
        assertThatThrownBy(() -> NotionContentFinder.extract(response, PAGE_ID))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_URL_NOT_FOUND));
    }

    @DisplayName("응답이 JSON이 아니면(<html>) 알 수 없는 오류 예외를 던진다.")
    @Test
    void extract_nonJsonResponse() {
        // given
        String response = "<html><body>Too Many Requests</body></html>";

        // when - then
        assertThatThrownBy(() -> NotionContentFinder.extract(response, PAGE_ID))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNKNOWN));
    }

    @DisplayName("응답 블록에 요청한 페이지(22dcb79c-...)가 없으면 링크를 찾을 수 없다는 예외를 던진다.")
    @Test
    void extract_missingPageBlock() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "other": {"value": {"value": {"type": "text", "properties": {"title": [["다른 블록"]]}}}}
                }}}
                """;

        // when - then
        assertThatThrownBy(() -> NotionContentFinder.extract(response, PAGE_ID))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_URL_NOT_FOUND));
    }

    @DisplayName("페이지 블록이 권한 정보(role: none)만 있고 종류가 없으면(접근할 수 없는 페이지) 링크를 찾을 수 없다는 예외를 던진다.")
    @Test
    void extract_inaccessiblePageBlock() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"role": "none"}}
                }}}
                """;

        // when - then
        assertThatThrownBy(() -> NotionContentFinder.extract(response, PAGE_ID))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ARTICLE_URL_NOT_FOUND));
    }

    @DisplayName("표의 행은 셀 글(나이, 이름)을 표에 지정된 열 순서대로 \" | \"로 이어 한 줄로 넣는다.")
    @Test
    void extract_tableRowsInColumnOrder() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["table"]}}},
                  "table": {"value": {"value": {"type": "table",
                    "format": {"table_block_column_order": ["age", "name"]}, "content": ["row"]}}},
                  "row": {"value": {"value": {"type": "table_row",
                    "properties": {"name": [["이름"]], "age": [["나이"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("나이 | 이름");
    }

    @DisplayName("표에 열 순서가 없으면 행의 셀 글(이름, 나이)을 셀 정보 순서대로 \" | \"로 잇는다.")
    @Test
    void extract_tableRowsWithoutColumnOrder() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["table"]}}},
                  "table": {"value": {"value": {"type": "table", "content": ["row"]}}},
                  "row": {"value": {"value": {"type": "table_row",
                    "properties": {"name": [["이름"]], "age": [["나이"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("이름 | 나이");
    }

    @DisplayName("동기화 블록 원본은 안의 블록(원본 글)을 넣는다.")
    @Test
    void extract_syncedBlockContainer() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["container"]}}},
                  "container": {"value": {"value": {"type": "transclusion_container", "content": ["source"]}}},
                  "source": {"value": {"value": {"type": "text", "properties": {"title": [["원본 글"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("원본 글");
    }

    @DisplayName("동기화 블록 참조는 가리키는 원본 블록의 글(원본 글)을 넣는다.")
    @Test
    void extract_syncedBlockReference() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["reference"]}}},
                  "reference": {"value": {"value": {"type": "transclusion_reference",
                    "format": {"transclusion_reference_pointer": {"id": "container", "table": "block"}}}}},
                  "container": {"value": {"value": {"type": "transclusion_container", "content": ["source"]}}},
                  "source": {"value": {"value": {"type": "text", "properties": {"title": [["원본 글"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("원본 글");
    }

    @DisplayName("동기화 블록 원본 안에서 자기 자신을 다시 참조해도 원본 글(원본 글)을 한 번만 넣는다.")
    @Test
    void extract_syncedBlockReferenceCycle() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["reference"]}}},
                  "reference": {"value": {"value": {"type": "transclusion_reference",
                    "format": {"transclusion_reference_pointer": {"id": "container", "table": "block"}}}}},
                  "container": {"value": {"value": {"type": "transclusion_container", "content": ["source", "self"]}}},
                  "source": {"value": {"value": {"type": "text", "properties": {"title": [["원본 글"]]}}}},
                  "self": {"value": {"value": {"type": "transclusion_reference",
                    "format": {"transclusion_reference_pointer": {"id": "container", "table": "block"}}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("원본 글");
    }

    @DisplayName("페이지·사용자 언급의 자리 표시(‣)는 빼고 앞뒤 글(담당 , 확인)만 잇는다.")
    @Test
    void extract_mentionPlaceholderRemoved() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["담당 "], ["‣", [["u", "26fe8d6e-3d52-4566-9cca-ccc88bcbc72e"]]],
                    ["‣", [["p", "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf7"]]], ["확인"]
                  ]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("담당 확인");
    }

    @DisplayName("날짜 언급은 자리 표시(‣) 대신 시작 날짜(2025-07-11)를 넣는다.")
    @Test
    void extract_dateMentionAsStartDate() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["‣", [["d", {"type": "date", "start_date": "2025-07-11"}]]], [" 회의"]
                  ]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("2025-07-11 회의");
    }

    @DisplayName("인라인 수식은 자리 표시(⁍) 대신 수식(x^2)을 넣는다.")
    @Test
    void extract_inlineEquationAsFormula() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["넓이는 "], ["⁍", [["e", "x^2"]]]
                  ]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("넓이는 x^2");
    }

    @DisplayName("이미지·파일·영상·음성·PDF 블록의 파일 이름(image.png)은 본문에 넣지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {"image", "file", "video", "audio", "pdf"})
    void extract_mediaFileNameSkipped(String mediaType) {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["media", "b1"]}}},
                  "media": {"value": {"value": {"type": "%s", "properties": {"title": [["image.png"]]}}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [["본문"]]}}}}
                }}}
                """.formatted(mediaType);

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("본문");
    }

    @DisplayName("셀이 모두 빈 표의 행은 \" |  | \" 같은 빈 줄을 넣지 않고 글이 있는 행(이름)만 넣는다.")
    @Test
    void extract_emptyTableRowSkipped() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["table"]}}},
                  "table": {"value": {"value": {"type": "table",
                    "format": {"table_block_column_order": ["a", "b", "c"]}, "content": ["empty", "row"]}}},
                  "empty": {"value": {"value": {"type": "table_row", "properties": {}}}},
                  "row": {"value": {"value": {"type": "table_row", "properties": {"a": [["이름"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("이름 |  | ");
    }

    @DisplayName("언급 서식(p, u)이 없이 사용자가 직접 쓴 기호(‣ 다음)는 언급 자리 표시가 아니므로 그대로 넣는다.")
    @Test
    void extract_typedPlaceholderSymbolKept() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [["‣"], [" 다음"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("‣ 다음");
    }

    @DisplayName("북마크 카드의 제목(Kakao Developers)은 본문에 넣지 않는다.")
    @Test
    void extract_bookmarkSkipped() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1", "card"]}},
                  "b1": {"value": {"type": "text", "properties": {"title": [["본문"]]}}},
                  "card": {"value": {"type": "bookmark", "properties": {"title": [["Kakao Developers"]]}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("본문");
    }

    @DisplayName("주소가 그대로 보이는 링크(https://docs.spring.io/a)는 빼고, 링크가 아닌 주소(http://localhost)는 남긴다.")
    @Test
    void extract_urlTextLinkSkipped() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1", "b2"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["출처: "], ["https://docs.spring.io/a", [["a", "https://docs.spring.io/a"]]]]}}}},
                  "b2": {"value": {"value": {"type": "code", "properties": {"title": [["http://localhost"]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("출처: \nhttp://localhost");
    }

    @DisplayName("주소가 그대로 보이는 링크라도 같은 줄에 글(로 요청한다)이 이어지거나 코드 서식(c)이면 남긴다.")
    @Test
    void extract_urlTextLinkInSentenceOrCodeKept() {
        // given
        String response = """
                {"recordMap": {"block": {
                  "22dcb79c-55d0-80e9-9ce5-fc68f41b9bf6": {"value": {"value": {
                    "type": "page", "properties": {"title": [["제목"]]}, "content": ["b1", "b2"]}}},
                  "b1": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["https://a.com", [["a", "https://a.com"]]], ["로 요청한다"]]}}}},
                  "b2": {"value": {"value": {"type": "text", "properties": {"title": [
                    ["https://b.com", [["c"], ["a", "https://b.com"]]]]}}}}
                }}}
                """;

        // when
        FinderCrawlResult result = NotionContentFinder.extract(response, PAGE_ID);

        // then
        assertThat(result.content()).isEqualTo("https://a.com로 요청한다\nhttps://b.com");
    }
}
