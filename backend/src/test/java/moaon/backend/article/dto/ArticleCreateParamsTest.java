package moaon.backend.article.dto;

import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ArticleCreateParamsTest {

    @DisplayName("아티클 제출 요청을 제출 파라미터로 변환한다.")
    @Test
    void from() {
        // given
        ArticleCreateRequest request = ArticleCreateRequest.builder()
                .projectId(1L)
                .title("제목")
                .summary("요약")
                .techStacks(List.of("Java", "Hibernate"))
                .draftId(2L)
                .sector("be")
                .topics(List.of("db"))
                .build();

        // when
        ArticleCreateParams params = ArticleCreateParams.from(request);

        // then
        assertThat(params).isEqualTo(new ArticleCreateParams(
                1L, "제목", "요약", List.of("Java", "Hibernate"), 2L, Sector.BE, List.of(Topic.DATABASE)));
    }
}
