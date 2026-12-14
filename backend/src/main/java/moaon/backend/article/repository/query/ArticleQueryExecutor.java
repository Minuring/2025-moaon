package moaon.backend.article.repository.query;

import moaon.backend.global.sql.SqlBuilder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.Article;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
class ArticleQueryExecutor {

    private final EntityManager em;

    @SuppressWarnings("unchecked")
    public <T> List<T> fetchRows(SqlBuilder.Statement statement) {
        return createQuery(statement).getResultList();
    }

    public List<Long> fetchIds(SqlBuilder.Statement statement) {
        return this.<Number>fetchRows(statement).stream()
                .map(Number::longValue)
                .toList();
    }

    public long fetchCount(SqlBuilder.Statement statement) {
        return ((Number) createQuery(statement).getSingleResult()).longValue();
    }

    public long estimateRowsToScan(int fetchSize, long matchedCount) {
        long approximateArticleCount = maxArticleId();
        // count(id)는 풀스캔해야하므로, id는 선형 증가하니까 max(id)면 대략적인 전체 수
        // max(id) / matchedCount = 전체 개수 / 필터된 수 = 전체에서 그 필터의 비율
        // 그 필터의 비율 * fetchsize = 페이지를 채우는 데 스캔해야 할 행의 수 (추정)
        return fetchSize * approximateArticleCount / matchedCount;
    }

    public List<Article> findAllInIdOrder(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Article> articleById = em.createQuery("SELECT a FROM Article a WHERE a.id IN :ids", Article.class)
                .setParameter("ids", ids)
                .getResultStream()
                .collect(Collectors.toMap(Article::getId, Function.identity()));
        return ids.stream().map(articleById::get).toList();
    }

    private long maxArticleId() {
        Number maxId = (Number) em.createNativeQuery("SELECT MAX(id) FROM article").getSingleResult();
        if (maxId == null) {
            return 0;
        }
        return maxId.longValue();
    }

    private Query createQuery(SqlBuilder.Statement statement) {
        Query query = em.createNativeQuery(statement.render());
        statement.bindUsedParameters(query);
        return query;
    }
}
