package moaon.backend.techStack;

import java.util.List;
import moaon.backend.techStack.domain.TechStackRegistration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechStackRegistrationRepository extends JpaRepository<TechStackRegistration, Long> {

    List<TechStackRegistration> findAllByOrderByIdDesc();

    boolean existsByTechStackName(String techStackName);

    List<TechStackRegistration> findAllByTechStackName(String techStackName);
}
