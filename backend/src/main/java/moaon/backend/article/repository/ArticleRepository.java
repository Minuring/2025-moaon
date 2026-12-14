package moaon.backend.article.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.Article;
import moaon.backend.article.dto.ArticleDto;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.repository.query.ArticleListQuery;
import moaon.backend.article.repository.query.ArticleTextSearchQuery;
import moaon.backend.article.repository.query.ProjectArticleQuery;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ArticleRepository {

    private final EntityManager em;
    private final ArticleListQuery listQuery;
    private final ArticleTextSearchQuery textSearchQuery;
    private final ProjectArticleQuery projectArticleQuery;

    @Transactional(readOnly = true)
    public ArticleSearchResult search(ArticleQueryCondition condition) {
        if (condition.search() != null) {
            return textSearchQuery.search(condition);
        }
        return listQuery.find(condition);
    }

    @Transactional(readOnly = true)
    public List<ArticleDto> findInProject(long projectId, ArticleQueryCondition condition) {
        return ArticleDto.convert(projectArticleQuery.find(projectId, condition));
    }

    @Transactional
    public Article save(Article a) {
        em.persist(a);
        return a;
    }

    @Transactional(readOnly = true)
    public Optional<Article> findById(Long id) {
        return Optional.ofNullable(em.find(Article.class, id));
    }

    @Transactional
    public int increaseClickCount(Long id) {
        return em.createQuery("update Article a set a.clicks = a.clicks + 1 where a.id = :id")
                .setParameter("id", id)
                .executeUpdate();
    }
}
