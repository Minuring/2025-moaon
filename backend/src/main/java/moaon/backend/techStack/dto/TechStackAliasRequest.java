package moaon.backend.techStack.dto;

import jakarta.validation.constraints.NotBlank;

public record TechStackAliasRequest(
        @NotBlank String aliasName,
        @NotBlank String targetName
) {
}
