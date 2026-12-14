package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

class ArticleSqlFragmentsTest {

    @DisplayName("enum은 이름을 작은따옴표로 감싸고, 숫자는 그대로, 시간은 'yyyy-MM-dd HH:mm:ss.SSSSSS' 형식을 작은따옴표로 감싼 SQL 리터럴로 만든다.")
    @Test
    void sqlLiteral() {
        // when - then
        assertAll(
                () -> assertThat(ArticleSqlFragments.sqlLiteral(Sector.BE)).isEqualTo("'BE'"),
                () -> assertThat(ArticleSqlFragments.sqlLiteral(7L)).isEqualTo("7"),
                () -> assertThat(ArticleSqlFragments.sqlLiteral(3)).isEqualTo("3"),
                () -> assertThat(ArticleSqlFragments.sqlLiteral(1.5)).isEqualTo("1.5"),
                () -> assertThat(ArticleSqlFragments.sqlLiteral(LocalDateTime.of(2026, 1, 2, 3, 4, 5, 6_000)))
                        .isEqualTo("'2026-01-02 03:04:05.000006'")
        );
    }

    @DisplayName("문자열은 SQL 리터럴로 만들지 않고 예외를 던진다.")
    @Test
    void sqlLiteralRejectsString() {
        // when - then
        assertThatThrownBy(() -> ArticleSqlFragments.sqlLiteral("' OR 1=1 --"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("sector는 a.sector 비교 조건으로, topic과 기술스택은 각각 article_topics, article_tech_stack에 해당 행이 있는지 보는 EXISTS 조건으로 만든다.")
    @Test
    void filterWhereClause() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .sector(Sector.BE)
                .topics(List.of(Topic.TROUBLESHOOTING))
                .techStacks(List.of(new TechStack(7L, "spring")))
                .build();

        // when
        List<String> conditions = ArticleSqlFragments.filterWhereClause(condition);

        // then
        assertThat(conditions).extracting(fragment -> new SqlBuilder().query(fragment).toString())
                .containsExactly(
                        "a.sector = 'BE'",
                        "EXISTS (SELECT 1 FROM article_topics t WHERE t.article_id = a.id AND t.topics = 'TROUBLESHOOTING')",
                        "EXISTS (SELECT 1 FROM article_tech_stack s WHERE s.article_id = a.id AND s.tech_stack_id = 7)");
    }

    @DisplayName("필터가 없으면 빈 조건 목록을 돌려준다.")
    @Test
    void filterWhereClauseWithoutFilter() {
        // when - then
        assertThat(ArticleSqlFragments.filterWhereClause(new ArticleQueryCondition())).isEmpty();
    }

    @DisplayName("힌트를 넘기면 EXISTS 서브쿼리의 SELECT 바로 뒤에 힌트를 넣는다.")
    @Test
    void filterWhereClauseWithHint() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .topics(List.of(Topic.ETC))
                .build();

        // when
        List<String> conditions = ArticleSqlFragments.filterWhereClause(condition, "/*+ NO_SEMIJOIN() */");

        // then
        assertThat(conditions).extracting(fragment -> new SqlBuilder().query(fragment).toString())
                .containsExactly(
                        "EXISTS (SELECT /*+ NO_SEMIJOIN() */ 1 FROM article_topics t WHERE t.article_id = a.id AND t.topics = 'ETC')");
    }

    @DisplayName("커서가 없으면 빈 조건 목록을 돌려준다.")
    @Test
    void cursorWhereClauseWithoutCursor() {
        // when - then
        assertThat(ArticleSqlFragments.cursorWhereClause(null, ArticleSortType.CREATED_AT, "a")).isEmpty();
    }

    @DisplayName("커서가 있으면 정렬값이 커서보다 작거나, 정렬값이 같고 id가 커서보다 작은 행만 남기는 조건을 만든다.")
    @Test
    void cursorWhereClause() {
        // given
        ArticleCursor cursor = new ArticleCursor(10, 5L);

        // when
        List<String> conditions = ArticleSqlFragments.cursorWhereClause(cursor, ArticleSortType.CLICKS, "x");

        // then
        assertThat(conditions).containsExactly("(x.clicks < 10 OR (x.clicks = 10 AND x.id < 5))");
    }

    @DisplayName("최신순은 created_at, 클릭순은 clicks, 관련도순은 score 내림차순 뒤에 id 내림차순을 붙인다.")
    @Test
    void sortDesc() {
        // when - then
        assertAll(
                () -> assertThat(ArticleSqlFragments.sortDesc(ArticleSortType.CREATED_AT, "a")).isEqualTo("a.created_at DESC, a.id DESC"),
                () -> assertThat(ArticleSqlFragments.sortDesc(ArticleSortType.CLICKS, "a")).isEqualTo("a.clicks DESC, a.id DESC"),
                () -> assertThat(ArticleSqlFragments.sortDesc(ArticleSortType.RELEVANCE, "x")).isEqualTo("x.score DESC, x.id DESC")
        );
    }

    @DisplayName("클릭순은 idx_clicks_id, 최신순은 idx_createdat_id 인덱스를 고른다.")
    @Test
    void sortIndexName() {
        // when - then
        assertAll(
                () -> assertThat(ArticleSqlFragments.sortIndexName(ArticleSortType.CLICKS)).isEqualTo("idx_clicks_id"),
                () -> assertThat(ArticleSqlFragments.sortIndexName(ArticleSortType.CREATED_AT)).isEqualTo("idx_createdat_id")
        );
    }
}
