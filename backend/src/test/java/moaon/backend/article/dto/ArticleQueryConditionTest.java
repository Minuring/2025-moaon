package moaon.backend.article.dto;

import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.global.domain.SearchKeyword;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

class ArticleQueryConditionTest {

    @DisplayName("관련도순 정렬인데 검색어가 없으면 CREATED_AT 정렬 기준을 선택한다.")
    @Test
    void from_relevance_with_no_searchKeyword() {
        // when
        ArticleQueryCondition condition = new ArticleQueryCondition(
                null,
                Sector.BE,
                List.of(),
                List.of(),
                ArticleSortType.RELEVANCE,
                10,
                null);

        // then
        assertThat(condition.sortType()).isEqualTo(ArticleSortType.CREATED_AT);
    }

    @DisplayName("관련도순 정렬이면서 검색어가 있으면 RELEVANCE 정렬 기준을 선택한다.")
    @Test
    void from_relevance_with_searchKeyword() {
        // when
        ArticleQueryCondition condition = new ArticleQueryCondition(
                new SearchKeyword("검색어"),
                Sector.BE,
                List.of(),
                List.of(),
                ArticleSortType.RELEVANCE,
                10,
                null);

        // then
        assertThat(condition.sortType()).isEqualTo(ArticleSortType.RELEVANCE);
    }

    @DisplayName("같은 topic이나 기술스택이 여러 번 오면 한 번만 받는다.")
    @Test
    void distinct_topics_and_techStacks() {
        // given
        TechStack spring = new TechStack(1L, "spring");

        // when
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .topics(List.of(Topic.ETC, Topic.ETC, Topic.TROUBLESHOOTING))
                .techStacks(List.of(spring, new TechStack(1L, "spring"), new TechStack(2L, "react")))
                .build();

        // then
        assertAll(
                () -> assertThat(condition.topics()).containsExactly(Topic.ETC, Topic.TROUBLESHOOTING),
                () -> assertThat(condition.techStackIds()).containsExactly(1L, 2L)
        );
    }

    @DisplayName("topic과 기술스택이 없으면 빈 목록으로 받는다.")
    @Test
    void null_topics_and_techStacks() {
        // when
        ArticleQueryCondition condition = new ArticleQueryCondition();

        // then
        assertAll(
                () -> assertThat(condition.topics()).isEmpty(),
                () -> assertThat(condition.techStacks()).isEmpty(),
                () -> assertThat(condition.hasFilter()).isFalse()
        );
    }
}
