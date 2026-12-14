package moaon.backend.article.repository;

import java.util.List;
import moaon.backend.article.domain.Article;
import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.dto.ArticleDto;

public record ArticleSearchResult(
        List<ArticleDto> articles,
        long totalCount,
        boolean hasNext,
        ArticleCursor nextCursor
) {

    public static ArticleSearchResult empty(long totalCount) {
        return new ArticleSearchResult(List.of(), totalCount, false, null);
    }

    public static ArticleSearchResult of(List<Article> articlesWithNextPageCheck, long totalCount, int limit, ArticleSortType sortType) {
        boolean hasNext = articlesWithNextPageCheck.size() > limit;
        if (!hasNext) {
            return new ArticleSearchResult(ArticleDto.convert(articlesWithNextPageCheck), totalCount, false, null);
        }
        List<Article> articles = articlesWithNextPageCheck.subList(0, limit);
        ArticleCursor nextCursor = ArticleCursor.of(articles.getLast(), sortType);
        return new ArticleSearchResult(ArticleDto.convert(articles), totalCount, true, nextCursor);
    }
}
