package moaon.backend.techStack.domain;

/**
 * 관리자가 새로 등록된 기술을 확인했는지 나타낸다.
 */
public enum TechStackRegistrationStatus {
    /** 아직 확인하지 않음 */
    PENDING,
    /** 새 기술로 그대로 두기로 함 */
    KEPT,
    /** 기존 기술과 같은 기술로 묶음 */
    MERGED
}
