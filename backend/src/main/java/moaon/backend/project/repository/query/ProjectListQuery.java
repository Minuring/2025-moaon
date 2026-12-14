package moaon.backend.project.repository.query;

import jakarta.annotation.Nullable;
import lombok.RequiredArgsConstructor;
import moaon.backend.global.domain.SearchKeyword;
import moaon.backend.global.sql.SqlBuilder;
import moaon.backend.project.ProjectCursor;
import moaon.backend.project.domain.Category;
import moaon.backend.project.domain.ProjectSortType;
import moaon.backend.project.domain.Projects;
import moaon.backend.project.dto.ProjectQueryCondition;
import moaon.backend.techStack.domain.TechStack;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ProjectListQuery {

    private static final String BLANK = " ";

    private final ProjectQueryExecutor executor;

    public Projects find(ProjectQueryCondition c) {
        long matchedCount = executor.fetchCount(countQuery(c));
        if (matchedCount == 0) {
            return Projects.empty(c.limit());
        }
        List<Long> ids = executor.fetchIds(idQuery(c));
        return new Projects(executor.findAllInIdOrder(ids), matchedCount, c.limit());
    }

    private SqlBuilder.Statement countQuery(ProjectQueryCondition c) {
        SqlBuilder sql = new SqlBuilder();
        return sql.query("""
                        SELECT COUNT(*)
                        FROM project p
                        {where}
                        """)
                .where(filterConditions(sql, c));
    }

    private SqlBuilder.Statement idQuery(ProjectQueryCondition c) {
        SqlBuilder sql = new SqlBuilder();
        String sortValue = sortValue(c.projectSortType());
        return sql.query("""
                        SELECT p.id
                        FROM project p
                        {where}
                        ORDER BY {orderBy}
                        LIMIT {limit}
                        """)
                .where(filterConditions(sql, c))
                .where(cursorCondition(sql, c.cursor(), sortValue))
                .orderBy(sortValue + " DESC, p.id DESC")
                .limit(c.limit() + 1);
    }

    private List<String> filterConditions(SqlBuilder sql, ProjectQueryCondition c) {
        List<String> conditions = new ArrayList<>();
        for (TechStack techStack : nullToEmpty(c.techStacks())) {
            conditions.add("EXISTS (SELECT 1 FROM project_tech_stack s WHERE s.project_id = p.id AND s.tech_stack_id = %s)"
                    .formatted(sql.bind(techStack.getId())));
        }
        for (Category category : nullToEmpty(c.categories())) {
            conditions.add("EXISTS (SELECT 1 FROM project_category c WHERE c.project_id = p.id AND c.category_id = %s)"
                    .formatted(sql.bind(category.getId())));
        }
        for (String word : searchWords(c.search())) {
            conditions.add("(p.title LIKE %1$s OR p.summary LIKE %1$s OR p.description LIKE %1$s)"
                    .formatted(sql.bind("%" + word + "%")));
        }
        return conditions;
    }

    private List<String> cursorCondition(SqlBuilder sql, @Nullable ProjectCursor<?> cursor, String sortValue) {
        if (cursor == null) {
            return List.of();
        }
        return List.of("(%1$s < %2$s OR (%1$s = %2$s AND p.id < %3$s))"
                .formatted(sortValue, sql.bind(cursor.getSortValue()), sql.bind(cursor.getLastId())));
    }

    private static String sortValue(@Nullable ProjectSortType sortType) {
        return switch (sortType) {
            case CREATED_AT -> "p.created_at";
            case VIEWS -> "p.views";
            case ARTICLE_COUNT -> "(SELECT COUNT(*) FROM article a WHERE a.project_id = p.id)";
            case null, default -> "(SELECT COUNT(*) FROM project_loved_members l WHERE l.project_id = p.id)";
        };
    }

    private static List<String> searchWords(@Nullable SearchKeyword searchKeyword) {
        if (searchKeyword == null) {
            return List.of();
        }
        return Arrays.stream(searchKeyword.replaceSpecialCharacters(BLANK).trim().split("\\s+"))
                .filter(word -> !word.isBlank())
                .toList();
    }

    private static <T> List<T> nullToEmpty(@Nullable List<T> values) {
        return values == null ? List.of() : values;
    }
}
