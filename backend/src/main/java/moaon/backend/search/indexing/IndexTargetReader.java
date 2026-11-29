package moaon.backend.search.indexing;

import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.search.query.ArticleDocument;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Component
public class IndexTargetReader {

    private static final String ARTICLE_COLUMNS = """
            ie.action,
            a.id AS article_id, a.title, a.summary, ac.content, a.article_url, a.clicks, a.created_at, a.sector,
            p.id AS project_id, p.title AS project_title
            """;

    private static final String PENDING_QUERY = """
            SELECT ie.entity_id, ie.required_revision AS revision,
            """ + ARTICLE_COLUMNS + """
            FROM index_event ie
            LEFT JOIN article a ON a.id = ie.entity_id
            LEFT JOIN project p ON p.id = a.project_id
            LEFT JOIN article_content ac ON ac.id = a.id
            WHERE ie.processed_revision < ie.required_revision
            ORDER BY ie.updated_at
            LIMIT :limit
            """;

    private static final String ARTICLES_AFTER_QUERY = """
            SELECT a.id AS entity_id, COALESCE(ie.required_revision, 0) AS revision,
            """ + ARTICLE_COLUMNS + """
            FROM article a
            LEFT JOIN project p ON p.id = a.project_id
            LEFT JOIN article_content ac ON ac.id = a.id
            LEFT JOIN index_event ie ON ie.entity_id = a.id
            WHERE a.id > :lastId
            ORDER BY a.id
            LIMIT :limit
            """;

    private static final String TECH_STACKS_QUERY = """
            SELECT ats.article_id, ts.name
            FROM article_tech_stack ats
            INNER JOIN tech_stack ts ON ts.id = ats.tech_stack_id
            WHERE ats.article_id IN (:ids)
            """;

    private static final String TOPICS_QUERY = """
            SELECT article_id, topics
            FROM article_topics
            WHERE article_id IN (:ids)
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public IndexTargetReader(DataSource dataSource) {
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }

    @Transactional(readOnly = true)
    public List<IndexTarget> readPending(int limit) {
        return read(PENDING_QUERY, Map.of("limit", limit));
    }

    public List<IndexTarget> readArticlesAfter(long lastId, int limit) {
        return read(ARTICLES_AFTER_QUERY, Map.of("lastId", lastId, "limit", limit));
    }

    private List<IndexTarget> read(String sql, Map<String, ?> params) {
        List<Row> rows = jdbcTemplate.query(sql, params, this::mapRow);
        List<Long> articleIds = rows.stream()
                .filter(Row::indexable)
                .map(Row::entityId)
                .toList();

        Map<Long, Set<String>> techStacks = fetchTechStacks(articleIds);
        Map<Long, Set<Topic>> topics = fetchTopics(articleIds);

        return rows.stream()
                .map(row -> row.toTarget(techStacks, topics))
                .toList();
    }

    private Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        long entityId = rs.getLong("entity_id");
        long revision = rs.getLong("revision");
        boolean articleExists = rs.getObject("article_id") != null;
        boolean deleteRequested = "DELETED".equals(rs.getString("action"));
        if (!articleExists || deleteRequested) {
            return new Row(entityId, revision, null);
        }

        ArticleColumns article = new ArticleColumns(
                rs.getString("title"),
                rs.getString("summary"),
                Objects.requireNonNullElse(rs.getString("content"), ""),
                Sector.valueOf(rs.getString("sector")),
                rs.getInt("clicks"),
                rs.getTimestamp("created_at").toLocalDateTime().truncatedTo(ChronoUnit.MILLIS),
                rs.getLong("project_id"),
                rs.getString("project_title"),
                rs.getString("article_url")
        );
        return new Row(entityId, revision, article);
    }

    private Map<Long, Set<String>> fetchTechStacks(List<Long> ids) {
        Map<Long, Set<String>> result = new HashMap<>();
        if (ids.isEmpty()) {
            return result;
        }
        jdbcTemplate.query(TECH_STACKS_QUERY, Map.of("ids", ids), rs -> {
            result.computeIfAbsent(rs.getLong("article_id"), k -> new HashSet<>()).add(rs.getString("name"));
        });
        return result;
    }

    private Map<Long, Set<Topic>> fetchTopics(List<Long> ids) {
        Map<Long, Set<Topic>> result = new HashMap<>();
        if (ids.isEmpty()) {
            return result;
        }
        jdbcTemplate.query(TOPICS_QUERY, Map.of("ids", ids), rs -> {
            result.computeIfAbsent(rs.getLong("article_id"), k -> new HashSet<>()).add(Topic.valueOf(rs.getString("topics")));
        });
        return result;
    }

    private record Row(long entityId, long revision, ArticleColumns article) {

        boolean indexable() {
            return article != null;
        }

        IndexTarget toTarget(Map<Long, Set<String>> techStacks, Map<Long, Set<Topic>> topics) {
            if (article == null) {
                return new IndexTarget(entityId, revision, null);
            }
            ArticleDocument document = new ArticleDocument(
                    entityId,
                    article.title(),
                    article.summary(),
                    article.content(),
                    article.sector(),
                    topics.getOrDefault(entityId, new HashSet<>()),
                    techStacks.getOrDefault(entityId, new HashSet<>()),
                    article.clicks(),
                    article.createdAt(),
                    article.projectId(),
                    article.projectTitle(),
                    article.url()
            );
            return new IndexTarget(entityId, revision, document);
        }
    }

    private record ArticleColumns(
            String title,
            String summary,
            String content,
            Sector sector,
            int clicks,
            LocalDateTime createdAt,
            long projectId,
            String projectTitle,
            String url
    ) {
    }
}
