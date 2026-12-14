package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.Article;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.repository.query.ArticleTextSearchQuery.SearchTerms;
import org.springframework.stereotype.Repository;

import java.util.List;

import static moaon.backend.article.repository.query.ArticleSqlFragments.*;

@Repository
@RequiredArgsConstructor
public class ProjectArticleQuery {

    private final ArticleQueryExecutor executor;

    public List<Article> find(long projectId, ArticleQueryCondition c) {
        if (c.search() == null) {
            return projectArticlesQuery(projectId, c);
        }
        SearchTerms terms = SearchTerms.of(c.search());
        if (terms.hasNoSearchableWord()) {
            return List.of();
        }
        return projectArticlesLikeQuery(projectId, c, terms);
    }

    private List<Article> projectArticlesQuery(long projectId, ArticleQueryCondition c) {
        SqlBuilder.Statement idQuery = new SqlBuilder().query("""
                        SELECT a.id
                        FROM article a
                        WHERE a.project_id = {projectId} {filters}
                        ORDER BY {orderBy}
                        LIMIT {limit}
                        """)
                .slot("projectId", sqlLiteral(projectId))
                .andConditions("filters", filterWhereClause(c))
                .orderBy(sortDesc(c.sortType(), "a"))
                .limit(c.limit());
        return executor.findAllInIdOrder(executor.fetchIds(idQuery));
    }

    private List<Article> projectArticlesLikeQuery(long projectId, ArticleQueryCondition c, SearchTerms terms) {
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement idQuery = sql.query("""
                        SELECT a.id
                        FROM article a
                        WHERE a.project_id = {projectId} {filters} AND {like}
                        ORDER BY {orderBy}
                        LIMIT {limit}
                        """)
                .slot("projectId", sqlLiteral(projectId))
                .andConditions("filters", filterWhereClause(c))
                .slot("like", terms.likeCondition(sql))
                .orderBy(sortDesc(c.sortType(), "a"))
                .limit(c.limit());
        return executor.findAllInIdOrder(executor.fetchIds(idQuery));
    }
}
