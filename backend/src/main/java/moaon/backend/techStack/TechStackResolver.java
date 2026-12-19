package moaon.backend.techStack;

import lombok.RequiredArgsConstructor;
import moaon.backend.techStack.domain.*;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class TechStackResolver {

    private final TechStackRepository techStackRepository;
    private final TechStackAliasRepository techStackAliasRepository;
    private final TechStackRegistrationRepository techStackRegistrationRepository;

    public List<TechStack> resolve(List<String> rawNames) {
        return rawNames.stream()
                .map(TechStack::normalize)
                .map(techStackRepository::findByName)
                .flatMap(Optional::stream)
                .toList();
    }

    public TechStackClassification classify(List<String> names) {
        return loadKnownTechStacks().classify(names);
    }

    public List<String> canonicalize(List<String> names) {
        return loadKnownTechStacks().canonicalize(names);
    }

    public List<TechStack> register(List<String> names, String articleUrl) {
        return names.stream()
                .map(name -> register(name, articleUrl))
                .toList();
    }

    private KnownTechStacks loadKnownTechStacks() {
        return new KnownTechStacks(techStackRepository.findAll(), techStackAliasRepository.findAll());
    }

    private TechStack register(String name, String articleUrl) {
        TechStack t = techStackRepository.save(TechStack.forRegistration(name));
        TechStackRegistration registration = new TechStackRegistration(t.getId(), t.getName(), name, articleUrl);
        techStackRegistrationRepository.save(registration);
        return t;
    }
}
