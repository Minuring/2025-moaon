package moaon.backend.global.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JsonExtractorTest {

    @Test
    @DisplayName("앞뒤 공백·문자를 제외한 첫 JSON 객체를 추출한다.")
    void extractJsonObject() {
        // given
        String text = "\n   \n{\"a\":{\"b\":1}} trailing";

        // when
        String json = JsonExtractor.extractJsonObject(text);

        // then
        assertThat(json).isEqualTo("{\"a\":{\"b\":1}}");
    }

    @Test
    @DisplayName("문자열 값 안의 중괄호({, })는 객체 경계로 세지 않는다.")
    void extractJsonObject_ignoresBracesInString() {
        // given
        String text = "{\"content\":\"{\\\"summary\\\":\\\"잘린 응답\",\"finish_reason\":\"length\"}";

        // when
        String json = JsonExtractor.extractJsonObject(text);

        // then
        assertThat(json).isEqualTo(text);
    }
}
