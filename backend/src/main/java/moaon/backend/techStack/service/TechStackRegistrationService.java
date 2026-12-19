package moaon.backend.techStack.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.techStack.ArticleTechStackRepository;
import moaon.backend.techStack.ProjectTechStackRepository;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.domain.TechStackRegistration;
import moaon.backend.techStack.dto.TechStackRegistrationResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechStackRegistrationService {

    private final TechStackRegistrationRepository techStackRegistrationRepository;
    private final ArticleTechStackRepository articleTechStackRepository;
    private final ProjectTechStackRepository projectTechStackRepository;

    public List<TechStackRegistrationResponse> findAll() {
        return techStackRegistrationRepository.findAllByOrderByIdDesc().stream()
                .map(registration -> TechStackRegistrationResponse.of(
                        registration,
                        articleTechStackRepository.countByTechStackId(registration.getTechStackId()),
                        projectTechStackRepository.countByTechStackId(registration.getTechStackId())))
                .toList();
    }

    @Transactional
    public void keep(Long registrationId) {
        TechStackRegistration registration = techStackRegistrationRepository.findById(registrationId)
                .orElseThrow(() -> new CustomException(ErrorCode.TECHSTACK_REGISTRATION_NOT_FOUND));
        registration.keep();
    }
}
