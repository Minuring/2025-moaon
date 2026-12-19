package moaon.backend.techStack.dto;

import java.time.LocalDateTime;
import moaon.backend.techStack.domain.TechStackRegistration;
import moaon.backend.techStack.domain.TechStackRegistrationStatus;

public record TechStackRegistrationResponse(
        Long id,
        LocalDateTime createdAt,
        String articleUrl,
        Long techStackId,
        String techStackName,
        String rawName,
        TechStackRegistrationStatus status,
        String mergedInto,
        long articleCount,
        long projectCount
) {

    public static TechStackRegistrationResponse of(
            TechStackRegistration registration, long articleCount, long projectCount) {
        return new TechStackRegistrationResponse(
                registration.getId(),
                registration.getCreatedAt(),
                registration.getArticleUrl(),
                registration.getTechStackId(),
                registration.getTechStackName(),
                registration.getRawName(),
                registration.getStatus(),
                registration.getMergedInto(),
                articleCount,
                projectCount
        );
    }
}
