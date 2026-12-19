package moaon.backend.techStack.domain;

import java.util.ArrayList;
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
        List<TechStack> found = new ArrayList<>();
        List<String> notFound = new ArrayList<>();
        distinctNamesByKey(names).forEach((key, name) -> {
            TechStack techStack = techStacksByKey.get(key);
            if (techStack == null) {
                notFound.add(name);
            } else {
                found.add(techStack);
            }
        });
        return new TechStackClassification(found, notFound);
    }

    /**
     * 이름들을 기술 목록의 표기로 바꾼다. 목록에 없는 이름은 입력한 표기 그대로 두고, 입력한 순서를 지킨다.
     * 같은 기술을 가리키는 이름은 하나로 합치고, 기호로만 된 이름은 버린다.
     */
    public List<String> canonicalize(List<String> names) {
        return distinctNamesByKey(names).entrySet().stream()
                .map(entry -> {
                    TechStack techStack = techStacksByKey.get(entry.getKey());
                    return techStack == null ? entry.getValue() : techStack.getName();
                })
                .toList();
    }

    // 기호로만 된 이름은 버리고, 같은 키의 이름은 처음 나온 표기만 남긴다.
    private Map<String, String> distinctNamesByKey(List<String> names) {
        Map<String, String> namesByKey = new LinkedHashMap<>();
        for (String name : names) {
            if (LETTER_OR_DIGIT.matcher(name).find()) {
                namesByKey.putIfAbsent(matchKeys.of(name), name);
            }
        }
        return namesByKey;
    }

    // 별칭(oauth20)이 기술 목록에도 있으면 대표 기술(oauth2)과 같은 키가 된다. 이때는 대표 기술을 남긴다.
    private TechStack preferAliasTarget(TechStack one, TechStack other) {
        return matchKeys.isAlias(one.getName()) ? other : one;
    }
}
