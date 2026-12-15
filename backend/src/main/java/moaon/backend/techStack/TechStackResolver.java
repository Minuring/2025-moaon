package moaon.backend.techStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackMatchKeys;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TechStackResolver {

    private static final Pattern LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{N}]");

    private final TechStackRepository techStackRepository;
    private final TechStackAliasRepository techStackAliasRepository;
    private final TechStackRegistrar techStackRegistrar;

    public List<TechStack> resolve(List<String> rawNames) {
        return rawNames.stream()
                .map(TechStack::normalize)
                .map(name -> techStackRepository.findByName(name)
                        .orElseThrow(() -> new CustomException(ErrorCode.TECHSTACK_NOT_FOUND)))
                .toList();
    }

    public List<TechStack> resolveOrRegister(List<String> rawNames, Long articleDraftId, String articleDraftUrl) {
        TechStackMatchKeys matchKeys = new TechStackMatchKeys(techStackAliasRepository.findAll());
        Map<String, TechStack> techStacksByMatchKey = techStackRepository.findAll().stream()
                .collect(Collectors.toMap(
                        techStack -> matchKeys.of(techStack.getName()),
                        Function.identity(),
                        (first, second) -> matchKeys.isAlias(first.getName()) ? second : first
                ));

        Map<String, TechStack> resolved = new LinkedHashMap<>();
        for (String rawName : rawNames) {
            if (isSymbolOnly(rawName)) {
                continue;
            }
            String key = matchKeys.of(rawName);
            TechStack techStack = techStacksByMatchKey.computeIfAbsent(
                    key, ignored -> registerOrFindRegistered(rawName, articleDraftId, articleDraftUrl));
            resolved.putIfAbsent(key, techStack);
        }
        return List.copyOf(resolved.values());
    }

    private TechStack registerOrFindRegistered(String rawName, Long articleDraftId, String articleDraftUrl) {
        TechStack techStack = TechStack.forRegistration(rawName);
        try {
            return techStackRegistrar.register(techStack, rawName, articleDraftId, articleDraftUrl);
        } catch (DataIntegrityViolationException concurrentlyRegistered) {
            return techStackRepository.findByName(techStack.getName())
                    .orElseThrow(() -> concurrentlyRegistered);
        }
    }

    private static boolean isSymbolOnly(String rawName) {
        return !LETTER_OR_DIGIT.matcher(rawName).find();
    }

}
