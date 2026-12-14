package moaon.backend.article.repository;

import moaon.backend.article.domain.Article;
import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.dto.ArticleDto;
import moaon.backend.fixture.Fixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

class ArticleSearchResultTest {

    @DisplayName("조회한 아티클이 limit 이하면 모두 담고 다음 페이지가 없다.")
    @Test
    void ofWithoutNextPage() {
        // given
        Article first = Fixtures.anyArticle();
        Article second = Fixtures.anyArticle();

        // when
        ArticleSearchResult result = ArticleSearchResult.of(List.of(first, second), 2, 2, ArticleSortType.CREATED_AT);

        // then
        assertAll(
                () -> assertThat(result.articles()).extracting(ArticleDto::id)
                        .containsExactly(first.getId(), second.getId()),
                () -> assertThat(result.totalCount()).isEqualTo(2),
                () -> assertThat(result.hasNext()).isFalse(),
                () -> assertThat(result.nextCursor()).isNull()
        );
    }

    @DisplayName("조회한 아티클이 limit보다 많으면 limit개만 담고, 마지막 아티클로 다음 커서를 만든다.")
    @Test
    void ofWithNextPage() {
        // given
        Article first = Fixtures.anyArticle();
        Article second = Fixtures.anyArticle();
        Article nextPageCheck = Fixtures.anyArticle();

        // when
        ArticleSearchResult result = ArticleSearchResult.of(
                List.of(first, second, nextPageCheck), 10, 2, ArticleSortType.CLICKS);

        // then
        assertAll(
                () -> assertThat(result.articles()).extracting(ArticleDto::id)
                        .containsExactly(first.getId(), second.getId()),
                () -> assertThat(result.totalCount()).isEqualTo(10),
                () -> assertThat(result.hasNext()).isTrue(),
                () -> assertThat(result.nextCursor()).isEqualTo(new ArticleCursor(second.getClicks(), second.getId()))
        );
    }

    @DisplayName("빈 결과는 아티클 없이 전체 건수만 담고 다음 페이지가 없다.")
    @Test
    void empty() {
        // when
        ArticleSearchResult result = ArticleSearchResult.empty(5);

        // then
        assertAll(
                () -> assertThat(result.articles()).isEmpty(),
                () -> assertThat(result.totalCount()).isEqualTo(5),
                () -> assertThat(result.hasNext()).isFalse(),
                () -> assertThat(result.nextCursor()).isNull()
        );
    }
}
