package moaon.backend.techStack.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TechStackRegistrationTest {

    @DisplayName("생성: 입력한 표기가 300자이면 컬럼 길이 255자까지만 남긴다.")
    @Test
    void truncatesLongRawName() {
        // given
        String rawName = "a".repeat(300);

        // when
        TechStackRegistration registration = new TechStackRegistration(1L, "spring", rawName, "https://blog.test/1");

        // then
        assertThat(registration.getRawName()).isEqualTo("a".repeat(255));
    }

    @DisplayName("생성: 새 등록 이력은 확인 전 상태다.")
    @Test
    void createdAsPending() {
        // when
        TechStackRegistration registration = new TechStackRegistration(1L, "hibernate", "Hibernate", "https://blog.test/1");

        // then
        assertThat(registration.getStatus()).isEqualTo(TechStackRegistrationStatus.PENDING);
    }

    @DisplayName("keep: 확인 전 이력을 유지 상태로 바꾼다.")
    @Test
    void keep() {
        // given
        TechStackRegistration registration = new TechStackRegistration(1L, "hibernate", "Hibernate", "https://blog.test/1");

        // when
        registration.keep();

        // then
        assertThat(registration.getStatus()).isEqualTo(TechStackRegistrationStatus.KEPT);
    }

    @DisplayName("keep: 이미 묶은 이력은 유지 상태로 바꿀 수 없다.")
    @Test
    void keep_alreadyMerged() {
        // given
        TechStackRegistration registration = new TechStackRegistration(1L, "oauth20", "OAuth 2.0", "https://blog.test/1");
        registration.mergeInto("oauth2");

        // when - then
        assertThatThrownBy(registration::keep)
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_REGISTRATION_ALREADY_PROCESSED));
    }

    @DisplayName("mergeInto: 묶음 상태로 바꾸고 묶은 대상 이름(oauth2)을 남긴다.")
    @Test
    void mergeInto() {
        // given
        TechStackRegistration registration = new TechStackRegistration(1L, "oauth20", "OAuth 2.0", "https://blog.test/1");

        // when
        registration.mergeInto("oauth2");

        // then
        assertAll(
                () -> assertThat(registration.getStatus()).isEqualTo(TechStackRegistrationStatus.MERGED),
                () -> assertThat(registration.getMergedInto()).isEqualTo("oauth2")
        );
    }
}
