package moaon.backend.techStack;

import moaon.backend.techStack.domain.TechStackAlias;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechStackAliasRepository extends JpaRepository<TechStackAlias, Long> {
}
