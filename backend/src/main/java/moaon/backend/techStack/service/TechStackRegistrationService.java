package moaon.backend.techStack.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.dto.TechStackRegistrationResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechStackRegistrationService {

    private final TechStackRegistrationRepository techStackRegistrationRepository;

    public List<TechStackRegistrationResponse> findAll() {
        return techStackRegistrationRepository.findAllByOrderByIdDesc().stream()
                .map(TechStackRegistrationResponse::from)
                .toList();
    }
}
