package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import jakarta.annotation.Nullable;
import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.dto.ArticleQueryCondition;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class ArticleSqlFragments {

    private static final DateTimeFormatter DATETIME_6_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS");

    private ArticleSqlFragments() {
    }

    static List<String> filterWhereClause(ArticleQueryCondition condition) {
        return filterWhereClause(condition, "");
    }

    static List<String> filterWhereClause(ArticleQueryCondition condition, String existsHint) {
        List<String> conditions = new ArrayList<>();
        if (condition.hasSector()) {
            conditions.add("a.sector = " + sqlLiteral(condition.sector()));
        }
        for (Topic topic : condition.topics()) {
            String hasTopic = new SqlBuilder().query("""
                            SELECT {hint} 1
                            FROM article_topics t
                            WHERE t.article_id = a.id AND t.topics = {topic}
                            """)
                    .slot("hint", existsHint)
                    .slot("topic", sqlLiteral(topic))
                    .render();
            conditions.add("EXISTS (" + hasTopic + ")");
        }
        for (Long techStackId : condition.techStackIds()) {
            String hasTechStack = new SqlBuilder().query("""
                            SELECT {hint} 1
                            FROM article_tech_stack s
                            WHERE s.article_id = a.id AND s.tech_stack_id = {techStackId}
                            """)
                    .slot("hint", existsHint)
                    .slot("techStackId", sqlLiteral(techStackId))
                    .render();
            conditions.add("EXISTS (" + hasTechStack + ")");
        }
        return conditions;
    }

    static List<String> cursorWhereClause(@Nullable ArticleCursor cursor, ArticleSortType sortType, String alias) {
        if (cursor == null) {
            return List.of();
        }
        String sortColumn = sortColumn(sortType, alias);
        String lastSortValue = sqlLiteral(cursor.getSortValue(sortType));
        String lastId = sqlLiteral(cursor.getLastId());
        return List.of("(%s < %s OR (%s = %s AND %s.id < %s))"
                .formatted(sortColumn, lastSortValue, sortColumn, lastSortValue, alias, lastId));
    }

    static String sortDesc(ArticleSortType sortType, String alias) {
        return "%s DESC, %s.id DESC".formatted(sortColumn(sortType, alias), alias);
    }

    static String sortIndexName(ArticleSortType sortType) {
        return switch (sortType) {
            case CLICKS -> "idx_clicks_id";
            case null, default -> "idx_createdat_id";
        };
    }

    static String sqlLiteral(Object typedValue) {
        return switch (typedValue) {
            case Enum<?> enumValue -> "'" + enumValue.name() + "'";
            case Long number -> number.toString();
            case Integer number -> number.toString();
            case Double number -> number.toString();
            case LocalDateTime dateTime -> "'" + DATETIME_6_FORMAT.format(dateTime) + "'";
            default -> throw new IllegalArgumentException("사용자 입력이 섞일 수 있는 값은 bind로 넘겨야 한다: " + typedValue.getClass());
        };
    }

    private static String sortColumn(ArticleSortType sortType, String alias) {
        String column = switch (sortType) {
            case RELEVANCE -> "score";
            case CLICKS -> "clicks";
            case null, default -> "created_at";
        };
        return alias + "." + column;
    }
}
