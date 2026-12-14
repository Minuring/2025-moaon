package moaon.backend.project.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.member.Member;
import moaon.backend.project.domain.Project;
import moaon.backend.project.domain.ProjectCategory;
import moaon.backend.project.domain.Projects;
import moaon.backend.project.dto.ProjectQueryCondition;
import moaon.backend.project.repository.query.ProjectListQuery;
import moaon.backend.techStack.domain.ProjectTechStack;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ProjectRepository {

    private final EntityManager em;
    private final ProjectListQuery listQuery;

    @Transactional(readOnly = true)
    public Projects findWithSearchConditions(ProjectQueryCondition condition) {
        return listQuery.find(condition);
    }

    @Transactional
    public Project save(Project project) {
        em.persist(project);
        return project;
    }

    @Transactional(readOnly = true)
    public Optional<Project> findById(Long id) {
        return Optional.ofNullable(em.find(Project.class, id));
    }

    @Transactional(readOnly = true)
    public Project getById(Long id) {
        return findById(id).orElseThrow(() -> new CustomException(ErrorCode.PROJECT_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Project findProjectWithMemberJoin(Long id) {
        return em.createQuery("SELECT p FROM Project p LEFT JOIN FETCH p.author WHERE p.id = :id", Project.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst()
                .orElseThrow(() -> new CustomException(ErrorCode.PROJECT_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public List<ProjectTechStack> findProjectTechStacksByProjectId(Long projectId) {
        return em.createQuery("SELECT pts FROM ProjectTechStack pts LEFT JOIN FETCH pts.techStack WHERE pts.project.id = :projectId", ProjectTechStack.class)
                .setParameter("projectId", projectId)
                .getResultList();
    }

    @Transactional(readOnly = true)
    public List<ProjectCategory> findProjectCategoriesByProjectId(Long projectId) {
        return em.createQuery("SELECT pc FROM ProjectCategory pc LEFT JOIN FETCH pc.category WHERE pc.project.id = :projectId", ProjectCategory.class)
                .setParameter("projectId", projectId)
                .getResultList();
    }

    @Transactional(readOnly = true)
    public List<Project> findByAuthor(Member author) {
        return em.createQuery("SELECT p FROM Project p WHERE p.author = :author", Project.class)
                .setParameter("author", author)
                .getResultList();
    }
}
