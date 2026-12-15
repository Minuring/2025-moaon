package moaon.backend.techStack.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TechStackTest {

    @DisplayName("normalize: 공백으로 구분된 이름을 camelCase로 변환한다")
    @Test
    void normalize_withSpaces() {
        assertThat(TechStack.normalize("tanstack query")).isEqualTo("tanstackQuery");
    }

    @DisplayName("normalize: 언더스코어로 구분된 이름을 camelCase로 변환한다")
    @Test
    void normalize_withUnderscore() {
        assertThat(TechStack.normalize("tanstack_query")).isEqualTo("tanstackQuery");
    }

    @DisplayName("normalize: 하이픈과 대소문자가 섞인 이름을 camelCase로 변환한다")
    @Test
    void normalize_withHyphenAndMixedCase() {
        assertThat(TechStack.normalize("TanStack-Query")).isEqualTo("tanstackQuery");
    }

    @DisplayName("normalize: 전부 대문자인 이름을 camelCase로 변환한다")
    @Test
    void normalize_allUppercase() {
        assertThat(TechStack.normalize("TANSTACK QUERY")).isEqualTo("tanstackQuery");
    }

    @DisplayName("normalize: 단일 단어는 소문자로만 변환한다")
    @Test
    void normalize_singleWord() {
        assertThat(TechStack.normalize("Java")).isEqualTo("java");
    }

    @DisplayName("normalize: 구분 기호로만 된 이름(-)은 예외 없이 빈 이름이 된다")
    @Test
    void normalize_separatorsOnly() {
        assertThat(TechStack.normalize("-")).isEmpty();
    }

    @DisplayName("forRegistration: 점이 든 이름(Next.js)은 점을 빼고 nextjs로 만든다")
    @Test
    void forRegistration_removesDots() {
        assertThat(TechStack.forRegistration("Next.js").getName()).isEqualTo("nextjs");
    }

    @DisplayName("forRegistration: 공백으로 구분된 이름(Spring Batch)은 camelCase(springBatch)로 만든다")
    @Test
    void forRegistration_withSpaces() {
        assertThat(TechStack.forRegistration("Spring Batch").getName()).isEqualTo("springBatch");
    }

    @DisplayName("matchKey: 대소문자·공백·점·밑줄·하이픈만 다른 이름(Spring Boot, spring_boot, Spring-Boot, spring.boot)은 같은 키(springboot)가 된다")
    @Test
    void matchKey_ignoresCaseAndSymbols() {
        assertThat(List.of("Spring Boot", "spring_boot", "Spring-Boot", "spring.boot"))
                .extracting(TechStack::matchKey)
                .containsOnly("springboot");
    }
}
