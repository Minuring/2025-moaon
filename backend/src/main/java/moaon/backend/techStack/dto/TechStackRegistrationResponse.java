package moaon.backend.techStack.dto;

import java.time.LocalDateTime;
import moaon.backend.techStack.domain.TechStackRegistration;

public record TechStackRegistrationResponse(
        LocalDateTime createdAt,
        Long articleDraftId,
        String articleDraftUrl,
        Long techStackId,
        String techStackName,
        String rawName
) {

    public static TechStackRegistrationResponse from(TechStackRegistration registration) {
        return new TechStackRegistrationResponse(
                registration.getCreatedAt(),
                registration.getArticleDraftId(),
                registration.getArticleDraftUrl(),
                registration.getTechStackId(),
                registration.getTechStackName(),
                registration.getRawName()
        );
    }
}
