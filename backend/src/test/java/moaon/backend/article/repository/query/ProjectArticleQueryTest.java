package moaon.backend.article.repository.query;

import moaon.backend.article.domain.Article;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.global.domain.SearchKeyword;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static moaon.backend.article.repository.query.StatementMatchers.sqlIs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;

class ProjectArticleQueryTest {

    private final ArticleQueryExecutor executor = Mockito.mock(ArticleQueryExecutor.class);
    private final ProjectArticleQuery projectArticleQuery = new ProjectArticleQuery(executor);

    @DisplayName("검색어가 없으면 프로젝트 id와 필터 조건으로 정렬 기준 내림차순 limit(20)건의 id를 조회한다.")
    @Test
    void findWithoutSearch() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .limit(20)
                .sector(Sector.BE)
                .sortType(ArticleSortType.CLICKS)
                .build();

        // when
        projectArticleQuery.find(9L, condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT a.id FROM article a
                WHERE a.project_id = 9 AND a.sector = 'BE'
                ORDER BY a.clicks DESC, a.id DESC LIMIT 20
                """)));
    }

    @DisplayName("조회한 id 목록을 그대로 넘겨 아티클을 불러온다.")
    @Test
    void loadArticlesByFetchedIds() {
        // given
        Mockito.when(executor.fetchIds(any())).thenReturn(List.of(4L, 2L));

        // when
        projectArticleQuery.find(9L, new ArticleQueryCondition());

        // then
        Mockito.verify(executor).findAllInIdOrder(List.of(4L, 2L));
    }

    @DisplayName("검색어가 있으면 전문검색 없이 프로젝트 id 조건과 단어 LIKE 조건으로 찾는다.")
    @Test
    void findWithSearch() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .limit(20)
                .search(new SearchKeyword("spring"))
                .sortType(ArticleSortType.CREATED_AT)
                .build();

        // when
        projectArticleQuery.find(9L, condition);

        // then
        Mockito.verify(executor).fetchIds(argThat(sqlIs("""
                SELECT a.id FROM article a
                WHERE a.project_id = 9 AND ((a.title LIKE '%spring%' OR a.summary LIKE '%spring%'))
                ORDER BY a.created_at DESC, a.id DESC LIMIT 20
                """)));
    }

    @DisplayName("검색어가 특수문자뿐이면 쿼리를 실행하지 않고 빈 목록을 돌려준다.")
    @Test
    void findWithoutSearchableWord() {
        // given
        ArticleQueryCondition condition = ArticleQueryCondition.builder()
                .search(new SearchKeyword("!@#"))
                .build();

        // when
        List<Article> articles = projectArticleQuery.find(9L, condition);

        // then
        assertThat(articles).isEmpty();
        Mockito.verifyNoInteractions(executor);
    }
}
