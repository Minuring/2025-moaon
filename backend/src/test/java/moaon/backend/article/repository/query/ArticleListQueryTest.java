package moaon.backend.article.repository.query;

import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.dto.ArticleDto;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.repository.ArticleSearchResult;
import moaon.backend.fixture.Fixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static moaon.backend.article.repository.query.StatementMatchers.sqlIs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;

class ArticleListQueryTest {

    private final ArticleQueryExecutor executor = Mockito.mock(ArticleQueryExecutor.class);
    private final ArticleCountQuery countQuery = Mockito.mock(ArticleCountQuery.class);
    private final ArticleListQuery listQuery = new ArticleListQuery(executor, countQuery);

    @DisplayName("조건에 맞는 아티클 수가 0이면 목록 쿼리를 실행하지 않고, 전체 건수 0인 빈 결과를 돌려준다.")
    @Test
    void findWhenNothingMatched() {
        // given
        Mockito.when(countQuery.count(any())).thenReturn(0L);

        // when
        ArticleSearchResult result = listQuery.find(new ArticleQueryCondition());

        // then
        assertAll(
                () -> assertThat(result.articles()).isEmpty(),
                () -> assertThat(result.totalCount()).isZero()
        );
        Mockito.verifyNoInteractions(executor);
    }

    @DisplayName("필터가 없으면 힌트 없이 정렬 기준 내림차순으로 limit(20)보다 1건 많은 21건의 id를 조회한다.")
    @Test
    void findWithoutFilter() {
        // given
        Mockito.when(countQuery.count(any())).thenReturn(100L);
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .limit(20)
                .sortType(ArticleSortType.CREATED_AT)
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT a.id FROM article a ORDER BY a.created_at DESC, a.id DESC LIMIT 21
                """)));
    }

    @DisplayName("조회한 id 순서대로 불러온 아티클과, 조건에 맞는 아티클 수를 전체 건수로 돌려준다.")
    @Test
    void findArticlesWithTotalCount() {
        // given
        Mockito.when(countQuery.count(any())).thenReturn(100L);
        Mockito.when(executor.fetchIds(any())).thenReturn(List.of(3L, 1L));
        Mockito.when(executor.findAllInIdOrder(List.of(3L, 1L))).thenReturn(List.of(
                Fixtures.articleBuilder().id(3L).build(),
                Fixtures.articleBuilder().id(1L).build()));

        // when
        ArticleSearchResult result = listQuery.find(new ArticleQueryCondition());

        // then
        assertAll(
                () -> assertThat(result.articles()).extracting(ArticleDto::id).containsExactly(3L, 1L),
                () -> assertThat(result.totalCount()).isEqualTo(100)
        );
    }

    @DisplayName("커서가 있으면 정렬 순서상 커서(정렬 값, id)보다 뒤에 있는 행만 조회한다.")
    @Test
    void findWithCursor() {
        // given
        Mockito.when(countQuery.count(any())).thenReturn(100L);
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .limit(20)
                .sortType(ArticleSortType.CLICKS)
                .cursor(new ArticleCursor(10, 5L))
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT a.id FROM article a
                WHERE (a.clicks < 10 OR (a.clicks = 10 AND a.id < 5))
                ORDER BY a.clicks DESC, a.id DESC LIMIT 21
                """)));
    }

    @DisplayName("필터가 있고 정렬 인덱스에서 훑을 행이 5,000건 이하로 추정되면 정렬 인덱스 힌트와 NO_SEMIJOIN 힌트를 붙여 조회한다.")
    @Test
    void findWithSortIndexHint() {
        // given
        Mockito.when(countQuery.count(any())).thenReturn(500L);
        Mockito.when(executor.estimateRowsToScan(21, 500)).thenReturn(5_000L);
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .limit(20)
                .topics(List.of(Topic.ETC))
                .sortType(ArticleSortType.CREATED_AT)
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT /*+ INDEX(a idx_createdat_id) */ a.id FROM article a
                WHERE EXISTS (SELECT /*+ NO_SEMIJOIN() */ 1 FROM article_topics t
                WHERE t.article_id = a.id AND t.topics = 'ETC' )
                ORDER BY a.created_at DESC, a.id DESC LIMIT 21
                """)));
    }

    @DisplayName("필터가 있고 정렬 인덱스에서 훑을 행이 5,000건을 넘게 추정되면 힌트 없이 조회한다.")
    @Test
    void findWithoutSortIndexHint() {
        // given
        Mockito.when(countQuery.count(any())).thenReturn(10L);
        Mockito.when(executor.estimateRowsToScan(21, 10)).thenReturn(5_001L);
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .limit(20)
                .topics(List.of(Topic.ETC))
                .sortType(ArticleSortType.CREATED_AT)
                .build();

        // when
        listQuery.find(condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT a.id FROM article a
                WHERE EXISTS (SELECT 1 FROM article_topics t
                WHERE t.article_id = a.id AND t.topics = 'ETC' )
                ORDER BY a.created_at DESC, a.id DESC LIMIT 21
                """)));
    }
}
