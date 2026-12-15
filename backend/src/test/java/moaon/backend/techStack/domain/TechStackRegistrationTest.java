package moaon.backend.techStack.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TechStackRegistrationTest {

    @DisplayName("생성: LLM 원래 표기가 300자이면 컬럼 길이 255자까지만 남긴다.")
    @Test
    void truncatesLongRawName() {
        // given
        String rawName = "a".repeat(300);

        // when
        TechStackRegistration registration =
                new TechStackRegistration(1L, "spring", rawName, 10L, "https://blog.test/1");

        // then
        assertThat(registration.getRawName()).isEqualTo("a".repeat(255));
    }
}
