package moaon.backend.techStack;

import java.util.List;
import java.util.Optional;
import moaon.backend.techStack.domain.TechStack;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechStackRepository extends JpaRepository<TechStack, Long> {

    Optional<TechStack> findByName(String name);

    List<TechStack> findAllByNameContaining(String name);
}
