package moaon.backend.techStack;

import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackRegistration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class TechStackRegistrar {

    private final TechStackRepository techStackRepository;
    private final TechStackRegistrationRepository techStackRegistrationRepository;

    @Transactional
    public TechStack register(TechStack techStack, String rawName, Long articleDraftId, String articleDraftUrl) {
        TechStack registered = techStackRepository.save(techStack);
        techStackRegistrationRepository.save(new TechStackRegistration(
                registered.getId(), registered.getName(), rawName, articleDraftId, articleDraftUrl));
        return registered;
    }
}
