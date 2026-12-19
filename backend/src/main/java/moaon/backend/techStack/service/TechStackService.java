package moaon.backend.techStack.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.dto.TechStackResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TechStackService {

    private final TechStackRepository techStackRepository;

    public List<TechStackResponse> searchByName(String name) {
        return techStackRepository.findAllByNameContaining(name).stream()
                .map(TechStackResponse::from)
                .toList();
    }
}
