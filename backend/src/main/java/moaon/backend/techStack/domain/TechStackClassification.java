package moaon.backend.techStack.domain;

import java.util.List;

/**
 * 기술 이름들을 기술 목록과 맞춰 본 결과.
 *
 * @param found    찾은 기술.
 * @param notFound 찾지 못한 이름(입력한 표기 그대로).
 */
public record TechStackClassification(
        List<TechStack> found,
        List<String> notFound
) {

    public TechStackClassification {
        found = List.copyOf(found);
        notFound = List.copyOf(notFound);
    }
}
