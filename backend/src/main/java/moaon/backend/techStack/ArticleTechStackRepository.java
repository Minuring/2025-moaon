package moaon.backend.techStack;

import moaon.backend.techStack.domain.ArticleTechStack;
import moaon.backend.techStack.domain.TechStack;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ArticleTechStackRepository extends JpaRepository<ArticleTechStack, Long> {

    @Query("SELECT ats.article.id FROM ArticleTechStack ats WHERE ats.techStack = :techStack")
    List<Long> findArticleIds(TechStack techStack);

    long countByTechStackId(Long techStackId);

    default void replace(TechStack from, TechStack to) {
        List<Long> alreadyLinkedToTarget = findArticleIds(to);
        if (!alreadyLinkedToTarget.isEmpty()) {
            deleteLinks(from, alreadyLinkedToTarget);
        }
        changeTechStack(from, to);
    }

    @Modifying
    @Query("DELETE FROM ArticleTechStack ats WHERE ats.techStack = :techStack AND ats.article.id IN :articleIds")
    void deleteLinks(TechStack techStack, List<Long> articleIds);

    @Modifying
    @Query("UPDATE ArticleTechStack ats SET ats.techStack = :to WHERE ats.techStack = :from")
    void changeTechStack(TechStack from, TechStack to);
}
