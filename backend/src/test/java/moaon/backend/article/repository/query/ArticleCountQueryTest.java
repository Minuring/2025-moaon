package moaon.backend.article.repository.query;

import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static moaon.backend.article.repository.query.StatementMatchers.sqlIs;
import static org.mockito.ArgumentMatchers.argThat;

class ArticleCountQueryTest {

    private final ArticleQueryExecutor executor = Mockito.mock(ArticleQueryExecutor.class);
    private final ArticleCountQuery countQuery = new ArticleCountQuery(executor);

    @DisplayName("필터가 없으면 article 테이블의 전체 행 수를 센다.")
    @Test
    void countWithoutFilter() {
        // when
        countQuery.count(new ArticleQueryCondition());

        // then
        Mockito.verify(executor).fetchCount(argThat(sqlIs("SELECT COUNT(*) FROM article")));
    }

    @DisplayName("필터가 있으면 기술스택, topic, sector 조건별 article id 집합을 INTERSECT한 결과의 행 수를 센다.")
    @Test
    void countWithFilters() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .sector(Sector.BE)
                .topics(List.of(Topic.ETC))
                .techStacks(List.of(new TechStack(7L, "spring")))
                .build();

        // when
        countQuery.count(condition);

        // then
        Mockito.verify(executor).fetchCount(argThat(sqlIs("""
                SELECT COUNT(*) FROM (
                SELECT article_id FROM article_tech_stack WHERE tech_stack_id = 7
                INTERSECT SELECT article_id FROM article_topics WHERE topics = 'ETC'
                INTERSECT SELECT id FROM article WHERE sector = 'BE' ) matched
                """)));
    }
}
