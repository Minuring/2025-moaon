package moaon.backend.article.repository.query;

import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.dto.ArticleDto;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.repository.ArticleSearchResult;
import moaon.backend.fixture.Fixtures;
import moaon.backend.global.domain.SearchKeyword;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static moaon.backend.article.repository.query.StatementMatchers.sqlIs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;

class ArticleTextSearchQueryTest {

    private final ArticleQueryExecutor executor = Mockito.mock(ArticleQueryExecutor.class);
    private final ArticleCountQuery countQuery = Mockito.mock(ArticleCountQuery.class);
    private final ArticleTextSearchQuery textSearchQuery = new ArticleTextSearchQuery(executor, countQuery);

    @DisplayName("검색어가 특수문자뿐이면 쿼리를 실행하지 않고, 전체 건수 0인 빈 결과를 돌려준다.")
    @Test
    void searchWithoutSearchableWord() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("!@#"))
                .sortType(ArticleSortType.RELEVANCE)
                .build();

        // when
        ArticleSearchResult result = textSearchQuery.search(condition);

        // then
        assertAll(
                () -> assertThat(result.articles()).isEmpty(),
                () -> assertThat(result.totalCount()).isZero()
        );
        Mockito.verifyNoInteractions(executor, countQuery);
    }

    @DisplayName("필터가 없으면 전문검색 점수가 0보다 큰 행 중, 앞 두 글자로 전문검색한 단어(리팩터링)를 단어 전체 LIKE로 다시 거른 행을 조회한다.")
    @Test
    void searchWithoutFilter() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("리팩터링"))
                .sortType(ArticleSortType.RELEVANCE)
                .limit(20)
                .build();

        // when
        textSearchQuery.search(condition);

        // then
        Mockito.verify(executor).fetchRows(argThat(sqlIs("""
                SELECT x.id, x.score, x.total FROM (
                SELECT a.id, a.created_at, a.clicks, MATCH (a.title, a.summary) AGAINST ('+리팩' IN BOOLEAN MODE) AS score, COUNT(*) OVER () AS total
                FROM article a
                WHERE MATCH (a.title, a.summary) AGAINST ('+리팩' IN BOOLEAN MODE) > 0.0 AND (a.title LIKE '%리팩터링%' OR a.summary LIKE '%리팩터링%') ) x
                ORDER BY x.score DESC, x.id DESC LIMIT 21
                """)));
    }

    @DisplayName("조회한 행의 id 순서대로 아티클을 불러오고, 행의 total 값을 전체 건수로 돌려준다.")
    @Test
    void searchResult() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("리팩터링"))
                .sortType(ArticleSortType.RELEVANCE)
                .limit(20)
                .build();
        Mockito.when(executor.<Object[]>fetchRows(any())).thenReturn(List.of(
                idScoreTotalRow(3L, 1.5, 2L),
                idScoreTotalRow(1L, 0.5, 2L)));
        Mockito.when(executor.findAllInIdOrder(List.of(3L, 1L))).thenReturn(List.of(
                Fixtures.articleBuilder().id(3L).build(),
                Fixtures.articleBuilder().id(1L).build()));

        // when
        ArticleSearchResult result = textSearchQuery.search(condition);

        // then
        assertAll(
                () -> assertThat(result.articles()).extracting(ArticleDto::id).containsExactly(3L, 1L),
                () -> assertThat(result.totalCount()).isEqualTo(2)
        );
    }

    @DisplayName("필터 조건에 맞는 아티클이 5만 건 이하이고 최신순이면, 전문검색 없이 LIKE 조건과 필터 조건으로 찾는다.")
    @Test
    void searchWithSmallFilterSortedByCreatedAt() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.CREATED_AT)
                .sector(Sector.BE)
                .limit(20)
                .build();
        Mockito.when(countQuery.count(condition)).thenReturn(50_000L);

        // when
        textSearchQuery.search(condition);

        // then
        Mockito.verify(executor).fetchRows(argThat(sqlIs("""
                SELECT x.id, x.score, x.total FROM (
                SELECT a.id, a.created_at, a.clicks, 0 AS score, COUNT(*) OVER () AS total
                FROM article a
                WHERE ((a.title LIKE '%성능%' OR a.summary LIKE '%성능%')) AND a.sector = 'BE' ) x
                ORDER BY x.created_at DESC, x.id DESC LIMIT 21
                """)));
    }

    @DisplayName("필터 조건에 맞는 아티클이 5만 건 이하이고 관련도순이면, LIKE 조건과 필터 조건으로 찾고 전문검색(MATCH)은 WHERE가 아닌 점수 컬럼에만 쓴다.")
    @Test
    void searchWithSmallFilterSortedByRelevance() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.RELEVANCE)
                .sector(Sector.BE)
                .limit(20)
                .build();
        Mockito.when(countQuery.count(condition)).thenReturn(50_000L);

        // when
        textSearchQuery.search(condition);

        // then
        Mockito.verify(executor).fetchRows(argThat(sqlIs("""
                SELECT x.id, x.score, x.total FROM (
                SELECT a.id, a.created_at, a.clicks, MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) AS score, COUNT(*) OVER () AS total
                FROM article a
                WHERE ((a.title LIKE '%성능%' OR a.summary LIKE '%성능%')) AND a.sector = 'BE' ) x
                ORDER BY x.score DESC, x.id DESC LIMIT 21
                """)));
    }

    @DisplayName("필터 조건에 맞는 아티클이 5만 건을 넘으면, 전문검색 점수가 0보다 큰 조건에 필터 조건을 AND로 붙여 찾는다.")
    @Test
    void searchWithLargeFilter() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.RELEVANCE)
                .sector(Sector.BE)
                .limit(20)
                .build();
        Mockito.when(countQuery.count(condition)).thenReturn(50_001L);

        // when
        textSearchQuery.search(condition);

        // then
        Mockito.verify(executor).fetchRows(argThat(sqlIs("""
                SELECT x.id, x.score, x.total FROM (
                SELECT a.id, a.created_at, a.clicks, MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) AS score, COUNT(*) OVER () AS total
                FROM article a
                WHERE MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) > 0.0 AND a.sector = 'BE' ) x
                ORDER BY x.score DESC, x.id DESC LIMIT 21
                """)));
    }

    @DisplayName("커서가 있으면 정렬 순서상 커서(점수, id)보다 뒤에 있는 행만 조회한다.")
    @Test
    void searchAfterCursor() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.RELEVANCE)
                .limit(1)
                .cursor(new ArticleCursor(2.0, 9L))
                .build();

        // when
        textSearchQuery.search(condition);

        // then
        Mockito.verify(executor).fetchRows(argThat(sqlIs("""
                SELECT x.id, x.score, x.total FROM (
                SELECT a.id, a.created_at, a.clicks, MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) AS score, COUNT(*) OVER () AS total
                FROM article a
                WHERE MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) > 0.0 ) x
                WHERE (x.score < 2.0 OR (x.score = 2.0 AND x.id < 9))
                ORDER BY x.score DESC, x.id DESC LIMIT 2
                """)));
    }

    @DisplayName("limit(1)보다 1건 많은 2건이 조회되면 1건만 돌려주고, 다음 페이지가 있으며 돌려준 마지막 행의 (점수, id)를 다음 커서로 준다.")
    @Test
    void searchNextPage() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.RELEVANCE)
                .limit(1)
                .build();
        Mockito.when(executor.<Object[]>fetchRows(any())).thenReturn(List.of(
                idScoreTotalRow(3L, 1.5, 5L),
                idScoreTotalRow(2L, 1.0, 5L)));
        Mockito.when(executor.findAllInIdOrder(List.of(3L, 2L))).thenReturn(List.of(
                Fixtures.articleBuilder().id(3L).build(),
                Fixtures.articleBuilder().id(2L).build()));

        // when
        ArticleSearchResult result = textSearchQuery.search(condition);

        // then
        assertAll(
                () -> assertThat(result.articles()).extracting(ArticleDto::id).containsExactly(3L),
                () -> assertThat(result.hasNext()).isTrue(),
                () -> assertThat(result.nextCursor()).isEqualTo(new ArticleCursor(1.5, 3L))
        );
    }

    @DisplayName("커서 없이 조회한 결과가 비어 있으면, 건수 쿼리 없이 전체 건수 0을 돌려준다.")
    @Test
    void searchEmptyFirstPage() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.RELEVANCE)
                .build();
        Mockito.when(executor.<Object[]>fetchRows(any())).thenReturn(List.of());

        // when
        ArticleSearchResult result = textSearchQuery.search(condition);

        // then
        assertThat(result.totalCount()).isZero();
        Mockito.verify(executor, Mockito.never()).fetchCount(any());
    }

    @DisplayName("커서 뒤 조회 결과가 비어 있으면, 검색 조건에 맞는 행 수를 세는 쿼리를 따로 실행해 전체 건수로 돌려준다.")
    @Test
    void searchEmptyPageAfterCursor() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("성능"))
                .sortType(ArticleSortType.RELEVANCE)
                .cursor(new ArticleCursor(0.1, 1L))
                .build();
        Mockito.when(executor.<Object[]>fetchRows(any())).thenReturn(List.of());
        Mockito.when(executor.fetchCount(any())).thenReturn(7L);

        // when
        ArticleSearchResult result = textSearchQuery.search(condition);

        // then
        assertThat(result.totalCount()).isEqualTo(7);
        Mockito.verify(executor).fetchCount(argThat(sqlIs("""
                SELECT COUNT(*) FROM (
                SELECT a.id, a.created_at, a.clicks, MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) AS score, COUNT(*) OVER () AS total
                FROM article a
                WHERE MATCH (a.title, a.summary) AGAINST ('+성능*' IN BOOLEAN MODE) > 0.0 ) matched
                """)));
    }

    private static Object[] idScoreTotalRow(long id, double score, long total) {
        return new Object[]{id, score, total};
    }
}
