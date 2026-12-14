package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.dto.ArticleQueryCondition;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

import static moaon.backend.article.repository.query.ArticleSqlFragments.sqlLiteral;

@Repository
@RequiredArgsConstructor
public class ArticleCountQuery {

    private final ArticleQueryExecutor executor;

    public long count(ArticleQueryCondition c) {
        if (c.hasFilter()) {
            return intersectionCountQuery(c);
        }
        return totalCountQuery();
    }

    private long totalCountQuery() {
        SqlBuilder.Statement countQuery = new SqlBuilder().query("""
                SELECT COUNT(*)
                FROM article
                """);
        return executor.fetchCount(countQuery);
    }

    private long intersectionCountQuery(ArticleQueryCondition c) {
        SqlBuilder sql = new SqlBuilder();
        SqlBuilder.Statement countQuery = sql.query("""
                        SELECT COUNT(*)
                        FROM ({filteredIds}) matched
                        """)
                .slot("filteredIds", idsIntersectionQuery(sql, c));
        return executor.fetchCount(countQuery);
    }

    private String idsIntersectionQuery(SqlBuilder sql, ArticleQueryCondition c) {
        List<String> idsPerFilter = new ArrayList<>();
        for (Long techStackId : c.techStackIds()) {
            idsPerFilter.add(sql.query("""
                            SELECT article_id
                            FROM article_tech_stack
                            WHERE tech_stack_id = {techStackId}
                            """)
                    .slot("techStackId", sqlLiteral(techStackId))
                    .render());
        }
        for (Topic topic : c.topics()) {
            idsPerFilter.add(sql.query("""
                            SELECT article_id
                            FROM article_topics
                            WHERE topics = {topic}
                            """)
                    .slot("topic", sqlLiteral(topic))
                    .render());
        }
        if (c.hasSector()) {
            idsPerFilter.add(sql.query("""
                            SELECT id
                            FROM article
                            WHERE sector = {sector}
                            """)
                    .slot("sector", sqlLiteral(c.sector()))
                    .render());
        }
        return String.join(" INTERSECT ", idsPerFilter);
    }
}
