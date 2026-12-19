package moaon.backend.techStack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "tech_stack_registration")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@EqualsAndHashCode(of = "id")
public class TechStackRegistration {

    private static final int MAX_RAW_NAME_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long techStackId;

    @Column(nullable = false)
    private String techStackName;

    @Column(nullable = false, length = MAX_RAW_NAME_LENGTH)
    private String rawName;

    @Column(nullable = false, length = 500)
    private String articleUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TechStackRegistrationStatus status;

    private String mergedInto;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public TechStackRegistration(
            Long techStackId, String techStackName, String rawName, String articleUrl) {
        this.techStackId = techStackId;
        this.techStackName = techStackName;
        this.rawName = rawName.substring(0, Math.min(rawName.length(), MAX_RAW_NAME_LENGTH));
        this.articleUrl = articleUrl;
        this.status = TechStackRegistrationStatus.PENDING;
    }

    public void keep() {
        if (status != TechStackRegistrationStatus.PENDING) {
            throw new CustomException(ErrorCode.TECHSTACK_REGISTRATION_ALREADY_PROCESSED);
        }
        this.status = TechStackRegistrationStatus.KEPT;
    }

    public void mergeInto(String targetName) {
        this.status = TechStackRegistrationStatus.MERGED;
        this.mergedInto = targetName;
    }
}
