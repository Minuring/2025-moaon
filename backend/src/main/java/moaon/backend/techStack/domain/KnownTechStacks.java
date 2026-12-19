package moaon.backend.techStack.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 기술 목록과 별칭 목록을 들고, 주어진 기술 이름들이 어느 기술인지 맞춰 본다.
 * 이름은 대소문자·공백·점·밑줄·하이픈을 무시하고 비교하며(TechStack.matchKey), 별칭이면 대표 기술로 바꿔 비교한다.
 */
public class KnownTechStacks {

    private static final Pattern LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{N}]");

    private final TechStackMatchKeys matchKeys;
    private final Map<String, TechStack> techStacksByKey;

    public KnownTechStacks(List<TechStack> techStacks, List<TechStackAlias> aliases) {
        this.matchKeys = new TechStackMatchKeys(aliases);
        this.techStacksByKey = techStacks.stream()
                .collect(Collectors.toMap(
                        techStack -> matchKeys.of(techStack.getName()),
                        Function.identity(),
                        this::preferAliasTarget
                ));
    }

    /**
     * 이름들을 찾은 기술과 찾지 못한 이름으로 나눈다.
     * 같은 기술을 가리키는 이름은 하나로 합치고, 기호로만 된 이름은 버린다.
     */
    public TechStackClassification classify(List<String> names) {
        Map<String, TechStack> found = new LinkedHashMap<>();
        Map<String, String> notFound = new LinkedHashMap<>();
        for (String name : names) {
            if (!LETTER_OR_DIGIT.matcher(name).find()) {
                continue;
            }
            String key = matchKeys.of(name);
            TechStack techStack = techStacksByKey.get(key);
            if (techStack == null) {
                notFound.putIfAbsent(key, name);
            } else {
                found.putIfAbsent(key, techStack);
            }
        }
        return new TechStackClassification(List.copyOf(found.values()), List.copyOf(notFound.values()));
    }

    // 별칭(oauth20)이 기술 목록에도 있으면 대표 기술(oauth2)과 같은 키가 된다. 이때는 대표 기술을 남긴다.
    private TechStack preferAliasTarget(TechStack one, TechStack other) {
        return matchKeys.isAlias(one.getName()) ? other : one;
    }
}
