package moaon.backend.techStack;

import java.util.List;
import moaon.backend.techStack.domain.ProjectTechStack;
import moaon.backend.techStack.domain.TechStack;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProjectTechStackRepository extends JpaRepository<ProjectTechStack, Long> {

    @Query("SELECT pts.project.id FROM ProjectTechStack pts WHERE pts.techStack = :techStack")
    List<Long> findProjectIds(TechStack techStack);

    long countByTechStackId(Long techStackId);

    default void replace(TechStack from, TechStack to) {
        List<Long> alreadyLinkedToTarget = findProjectIds(to);
        if (!alreadyLinkedToTarget.isEmpty()) {
            deleteLinks(from, alreadyLinkedToTarget);
        }
        changeTechStack(from, to);
    }

    @Modifying
    @Query("DELETE FROM ProjectTechStack pts WHERE pts.techStack = :techStack AND pts.project.id IN :projectIds")
    void deleteLinks(TechStack techStack, List<Long> projectIds);

    @Modifying
    @Query("UPDATE ProjectTechStack pts SET pts.techStack = :to WHERE pts.techStack = :from")
    void changeTechStack(TechStack from, TechStack to);
}
