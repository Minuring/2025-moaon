package moaon.backend.project.repository.query;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import moaon.backend.global.sql.SqlBuilder;
import moaon.backend.project.domain.Project;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
class ProjectQueryExecutor {

    private final EntityManager em;

    @SuppressWarnings("unchecked")
    public List<Long> fetchIds(SqlBuilder.Statement statement) {
        List<Number> ids = createQuery(statement).getResultList();
        return ids.stream()
                .map(Number::longValue)
                .toList();
    }

    public long fetchCount(SqlBuilder.Statement statement) {
        return ((Number) createQuery(statement).getSingleResult()).longValue();
    }

    public List<Project> findAllInIdOrder(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Project> projectById = em.createQuery("SELECT p FROM Project p WHERE p.id IN :ids", Project.class)
                .setParameter("ids", ids)
                .getResultStream()
                .collect(Collectors.toMap(Project::getId, Function.identity()));
        return ids.stream().map(projectById::get).toList();
    }

    private Query createQuery(SqlBuilder.Statement statement) {
        Query query = em.createNativeQuery(statement.render());
        statement.bindUsedParameters(query);
        return query;
    }
}
