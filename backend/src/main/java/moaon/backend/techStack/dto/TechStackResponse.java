package moaon.backend.techStack.dto;

import moaon.backend.techStack.domain.TechStack;

public record TechStackResponse(
        Long id,
        String name
) {

    public static TechStackResponse from(TechStack techStack) {
        return new TechStackResponse(techStack.getId(), techStack.getName());
    }
}
