package moaon.backend.techStack.domain;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class TechStackMatchKeys {

    private final Map<String, String> targetKeyByAliasKey;

    public TechStackMatchKeys(List<TechStackAlias> aliases) {
        this.targetKeyByAliasKey = aliases.stream()
                .collect(Collectors.toMap(TechStackAlias::getAliasKey, TechStackAlias::getTargetKey));
    }

    public String of(String name) {
        String key = TechStack.matchKey(name);
        return targetKeyByAliasKey.getOrDefault(key, key);
    }

    public boolean isAlias(String name) {
        return targetKeyByAliasKey.containsKey(TechStack.matchKey(name));
    }

    public boolean isAliasTarget(String name) {
        return targetKeyByAliasKey.containsValue(TechStack.matchKey(name));
    }
}
