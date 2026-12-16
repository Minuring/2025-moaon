package moaon.backend.article.draft.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NotionMissingBlocksTest {

    private static final String PAGE_ID = "page";
    private static final Duration ENOUGH_TIME = Duration.ofMinutes(1);

    private final List<List<String>> requests = new ArrayList<>();

    @DisplayName("첫 응답에 없는 토글 안의 블록(답변)과 그 안의 블록(근거)을 빠진 것이 없을 때까지 추가로 요청해 본문에 넣는다.")
    @Test
    void addMissingBlocks_untilNothingIsMissing() throws JsonProcessingException {
        // given
        ObjectNode blocks = blocks("""
                {"page": {"value": {"type": "page", "content": ["toggle"]}},
                 "toggle": {"value": {"type": "toggle", "properties": {"title": [["질문"]]}, "content": ["answer"]}}}
                """);
        ObjectNode notion = blocks("""
                {"answer": {"value": {"type": "text", "properties": {"title": [["답변"]]}, "content": ["reason"]}},
                 "reason": {"value": {"type": "text", "properties": {"title": [["근거"]]}}}}
                """);

        // when
        NotionContentFinder.addMissingBlocks(blocks, PAGE_ID, ids -> respond(notion, ids), ENOUGH_TIME);

        // then
        assertAll(
                () -> assertThat(requests).containsExactly(List.of("answer"), List.of("reason")),
                () -> assertThat(NotionContentFinder.extract(blocks, PAGE_ID).content()).isEqualTo("질문\n답변\n근거")
        );
    }

    @DisplayName("빠진 블록이 없거나 하위 페이지(다른 글) 안의 블록만 빠졌으면 추가로 요청하지 않는다.")
    @Test
    void addMissingBlocks_notRequestedWhenComplete() throws JsonProcessingException {
        // given
        ObjectNode blocks = blocks("""
                {"page": {"value": {"type": "page", "content": ["b1", "sub"]}},
                 "b1": {"value": {"type": "text", "properties": {"title": [["글"]]}}},
                 "sub": {"value": {"type": "page", "properties": {"title": [["다른 글"]]}, "content": ["inner"]}}}
                """);

        // when
        NotionContentFinder.addMissingBlocks(blocks, PAGE_ID, ids -> respond(blocks, ids), ENOUGH_TIME);

        // then
        assertThat(requests).isEmpty();
    }

    @DisplayName("접근할 수 없어 응답에 오지 않는 블록(secret)은 한 번만 요청한다.")
    @Test
    void addMissingBlocks_inaccessibleBlockRequestedOnce() throws JsonProcessingException {
        // given
        ObjectNode blocks = blocks("""
                {"page": {"value": {"type": "page", "content": ["secret"]}}}
                """);
        ObjectNode notion = blocks("{}");

        // when
        NotionContentFinder.addMissingBlocks(blocks, PAGE_ID, ids -> respond(notion, ids), ENOUGH_TIME);

        // then
        assertThat(requests).containsExactly(List.of("secret"));
    }

    @DisplayName("추가 요청이 실패하면 예외 대신 이미 받은 글(질문)만으로 본문을 만든다.")
    @Test
    void addMissingBlocks_keepLoadedBlocksOnFailure() throws JsonProcessingException {
        // given
        ObjectNode blocks = blocks("""
                {"page": {"value": {"type": "page", "content": ["toggle"]}},
                 "toggle": {"value": {"type": "toggle", "properties": {"title": [["질문"]]}, "content": ["answer"]}}}
                """);

        // when
        NotionContentFinder.addMissingBlocks(blocks, PAGE_ID, ids -> {
            throw new CustomException(ErrorCode.UNKNOWN);
        }, ENOUGH_TIME);

        // then
        assertThat(NotionContentFinder.extract(blocks, PAGE_ID).content()).isEqualTo("질문");
    }

    @DisplayName("추가 요청에 쓸 수 있는 시간(0초)이 지나면 더 요청하지 않는다.")
    @Test
    void addMissingBlocks_stopAfterTimeLimit() throws JsonProcessingException {
        // given
        ObjectNode blocks = blocks("""
                {"page": {"value": {"type": "page", "content": ["b1"]}}}
                """);

        // when
        NotionContentFinder.addMissingBlocks(blocks, PAGE_ID, ids -> respond(blocks, ids), Duration.ZERO);

        // then
        assertThat(requests).isEmpty();
    }

    @DisplayName("원본을 가리키는 ID가 없는 동기화 블록은 요청에서 빼고 나머지 빠진 블록(b1)만 요청한다.")
    @Test
    void addMissingBlocks_syncedReferenceWithoutPointer() throws JsonProcessingException {
        // given
        ObjectNode blocks = blocks("""
                {"page": {"value": {"type": "page", "content": ["synced", "b1"]}},
                 "synced": {"value": {"type": "transclusion_reference"}}}
                """);
        ObjectNode notion = blocks("""
                {"b1": {"value": {"type": "text", "properties": {"title": [["글"]]}}}}
                """);

        // when
        NotionContentFinder.addMissingBlocks(blocks, PAGE_ID, ids -> respond(notion, ids), ENOUGH_TIME);

        // then
        assertThat(requests).containsExactly(List.of("b1"));
    }

    @DisplayName("추가 요청의 응답 상태가 200이 아니면(429) 블록이 없는 응답으로 보지 않고 예외를 던진다.")
    @Test
    void readMissingBlocks_errorStatus() {
        // when - then
        assertThatThrownBy(() -> NotionContentFinder.readMissingBlocks(429, "{\"name\": \"RateLimited\"}"))
                .isInstanceOf(CustomException.class)
                .hasMessage(ErrorCode.UNKNOWN.getMessage());
    }

    private JsonNode respond(ObjectNode notion, List<String> ids) {
        requests.add(ids);
        return notion.deepCopy().retain(ids);
    }

    private ObjectNode blocks(String json) throws JsonProcessingException {
        return (ObjectNode) new ObjectMapper().readTree(json);
    }
}
