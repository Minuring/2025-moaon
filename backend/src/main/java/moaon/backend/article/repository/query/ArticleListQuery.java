package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.Article;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.repository.ArticleSearchResult;
import org.springframework.stereotype.Repository;

import java.util.List;

import static moaon.backend.article.repository.query.ArticleSqlFragments.*;

@Repository
@RequiredArgsConstructor
public class ArticleListQuery {

    // 정렬 인덱스에서 이보다 많이 훑게 되면 필터에서 출발하는 편이 빠름
    private static final long MAX_ROWS_SORT_INDEX_WIN = 5_000;

    private final ArticleQueryExecutor executor;
    private final ArticleCountQuery countQuery;

    public ArticleSearchResult find(ArticleQueryCondition c) {
        long matchedCount = countQuery.count(c);
        if (matchedCount == 0) {
            return ArticleSearchResult.empty(0);
        }
        List<Article> articles = findArticles(c, matchedCount);
        return ArticleSearchResult.of(articles, matchedCount, c.limit(), c.sortType());
    }

    private List<Article> findArticles(ArticleQueryCondition c, long matchedCount) {
        boolean sortIndexScanIsCheaper = c.hasFilter()
                && executor.estimateRowsToScan(c.limitPlusOne(), matchedCount) <= MAX_ROWS_SORT_INDEX_WIN;
        if (sortIndexScanIsCheaper) {
            return sortIndexHintQuery(c);
        }
        return generalListQuery(c);
    }

    private List<Article> sortIndexHintQuery(ArticleQueryCondition c) {
        SqlBuilder.Statement idQuery = new SqlBuilder().query("""
                        SELECT /*+ INDEX(a {sortIndex}) */ a.id
                        FROM article a
                        {where}
                        ORDER BY {orderBy}
                        LIMIT {limit}
                        """)
                .slot("sortIndex", sortIndexName(c.sortType()))
                .where(filterWhereClause(c, "/*+ NO_SEMIJOIN() */"))
                .where(cursorWhereClause(c.cursor(), c.sortType(), "a"))
                .orderBy(sortDesc(c.sortType(), "a"))
                .limit(c.limitPlusOne());
        return executor.findAllInIdOrder(executor.fetchIds(idQuery));
    }

    private List<Article> generalListQuery(ArticleQueryCondition c) {
        SqlBuilder.Statement idQuery = new SqlBuilder().query("""
                        SELECT a.id
                        FROM article a
                        {where}
                        ORDER BY {orderBy}
                        LIMIT {limit}
                        """)
                .where(filterWhereClause(c))
                .where(cursorWhereClause(c.cursor(), c.sortType(), "a"))
                .orderBy(sortDesc(c.sortType(), "a"))
                .limit(c.limitPlusOne());
        return executor.findAllInIdOrder(executor.fetchIds(idQuery));
    }
}
