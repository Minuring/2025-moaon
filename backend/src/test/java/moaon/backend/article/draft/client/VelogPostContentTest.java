package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VelogPostContentTest {

    @DisplayName("Markdown 기호·이미지·링크 주소(velog.velcdn.com, docs.spring.io)를 빼고 글만 추출한다.")
    @Test
    void extractContent_textOnly() {
        // given
        String markdown = """
                ## 서론
                **굵은** 글과 [공식 문서](https://docs.spring.io/a)
                ![캡처](https://velog.velcdn.com/a.png)
                <img src="https://velog.velcdn.com/b.png"> <b>강조</b>
                """;

        // when
        String content = VelogContentFinder.extractContent(markdown);

        // then
        assertThat(content).isEqualTo("서론 굵은 글과 공식 문서 강조");
    }

    @DisplayName("코드 블록 안의 기호(List<String>, # 주석)는 그대로 두고 표는 칸의 글만 추출한다.")
    @Test
    void extractContent_codeAndTable() {
        // given
        String markdown = """
                ```java
                List<String> a; // # 주석
                ```

                | 이름 | 값 |
                |---|---|
                | a | 1 |
                """;

        // when
        String content = VelogContentFinder.extractContent(markdown);

        // then
        assertThat(content).isEqualTo("List<String> a; // # 주석\n 이름 값 a 1");
    }

    @DisplayName("닫는 굵게 표시 바로 뒤에 조사가 붙어도(**\"JPA\"**는) 별표를 남기지 않는다.")
    @Test
    void extractContent_boldFollowedByParticle() {
        // when
        String content = VelogContentFinder.extractContent("**\"JPA\"**는 `2**3` 이다");

        // then
        assertThat(content).isEqualTo("\"JPA\"는 2**3 이다");
    }

    @DisplayName("HTML 태그가 아닌 꺾쇠 글자(List<EventStream>, Call<ApiResponse<T>>)는 본문으로 남긴다.")
    @Test
    void extractContent_keepGenerics() {
        // when
        String content = VelogContentFinder.extractContent("List<EventStream>과 Call<ApiResponse<T>>는 <b>제네릭</b>");

        // then
        assertThat(content).isEqualTo("List<EventStream>과 Call<ApiResponse<T>>는 제네릭");
    }

    @DisplayName("굵게 표시가 아닌 별표 두 개(2 ** 3, src/**/*.java)는 본문으로 남긴다.")
    @Test
    void extractContent_keepDoubleAsterisks() {
        // when
        String content = VelogContentFinder.extractContent("2 ** 3 이고 경로는 src/**/*.java 이다");

        // then
        assertThat(content).isEqualTo("2 ** 3 이고 경로는 src/**/*.java 이다");
    }

    @DisplayName("링크 글 없이 주소만 쓴 것(https://docs.spring.io/a)은 빼고 코드 안의 주소(http://localhost)는 남긴다.")
    @Test
    void extractContent_withoutUrlText() {
        // given
        String markdown = """
                본문 https://docs.spring.io/a

                `curl http://localhost`
                """;

        // when
        String content = VelogContentFinder.extractContent(markdown);

        // then
        assertThat(content).isEqualTo("본문 curl http://localhost");
    }
}
