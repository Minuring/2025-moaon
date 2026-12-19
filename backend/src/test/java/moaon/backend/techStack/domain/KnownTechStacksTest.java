package moaon.backend.techStack.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KnownTechStacksTest {

    @DisplayName("classify: 대소문자·공백·점만 다른 이름(Spring Boot, Node.js)도 기술(springboot, nodejs)로 찾는다.")
    @Test
    void classify_ignoresCaseAndSymbols() {
        TechStack springboot = new TechStack(1L, "springboot");
        TechStack nodejs = new TechStack(2L, "nodejs");
        KnownTechStacks known = new KnownTechStacks(List.of(springboot, nodejs), List.of());

        TechStackClassification result = known.classify(List.of("Spring Boot", "Node.js"));

        assertThat(result.found()).containsExactly(springboot, nodejs);
    }

    @DisplayName("classify: 별칭(GitHub Actions)은 대표 기술(githubaction)로 찾는다.")
    @Test
    void classify_findsAliasTarget() {
        TechStack githubaction = new TechStack(1L, "githubaction");
        KnownTechStacks known = new KnownTechStacks(
                List.of(githubaction), List.of(new TechStackAlias("githubactions", "githubaction")));

        TechStackClassification result = known.classify(List.of("GitHub Actions"));

        assertThat(result.found()).containsExactly(githubaction);
    }

    @DisplayName("classify: 별칭 이름(oauth20)이 기술 목록에도 있고 대표 기술(oauth2)보다 앞에 있어도, OAuth 2.0은 대표 기술로 찾는다.")
    @Test
    void classify_prefersAliasTargetOverAliasRow() {
        TechStack oauth20 = new TechStack(9L, "oauth20");
        TechStack oauth2 = new TechStack(3L, "oauth2");
        KnownTechStacks known = new KnownTechStacks(
                List.of(oauth20, oauth2), List.of(new TechStackAlias("oauth20", "oauth2")));

        TechStackClassification result = known.classify(List.of("OAuth 2.0"));

        assertThat(result.found()).containsExactly(oauth2);
    }

    @DisplayName("classify: 별칭 이름(oauth20)이 기술 목록에도 있고 대표 기술(oauth2)보다 뒤에 있어도, OAuth 2.0은 대표 기술로 찾는다.")
    @Test
    void classify_prefersAliasTargetRegardlessOfOrder() {
        TechStack oauth2 = new TechStack(3L, "oauth2");
        TechStack oauth20 = new TechStack(9L, "oauth20");
        KnownTechStacks known = new KnownTechStacks(
                List.of(oauth2, oauth20), List.of(new TechStackAlias("oauth20", "oauth2")));

        TechStackClassification result = known.classify(List.of("OAuth 2.0"));

        assertThat(result.found()).containsExactly(oauth2);
    }

    @DisplayName("classify: 기술 목록에 없는 이름(Hibernate)은 입력한 표기 그대로 찾지 못한 이름으로 나눈다.")
    @Test
    void classify_unknownNameAsNotFound() {
        KnownTechStacks known = new KnownTechStacks(List.of(), List.of());

        TechStackClassification result = known.classify(List.of("Hibernate"));

        assertThat(result.notFound()).containsExactly("Hibernate");
    }

    @DisplayName("classify: 이름 일부만 같은 기술(Java와 javascript)은 찾지 못한 이름으로 나눈다.")
    @Test
    void classify_partialNameAsNotFound() {
        KnownTechStacks known = new KnownTechStacks(List.of(new TechStack(1L, "javascript")), List.of());

        TechStackClassification result = known.classify(List.of("Java"));

        assertThat(result.notFound()).containsExactly("Java");
    }

    @DisplayName("classify: 같은 기술을 가리키는 이름(Spring Boot, springboot)은 한 번만 찾는다.")
    @Test
    void classify_findsSameTechStackOnce() {
        TechStack springboot = new TechStack(1L, "springboot");
        KnownTechStacks known = new KnownTechStacks(List.of(springboot), List.of());

        TechStackClassification result = known.classify(List.of("Spring Boot", "springboot"));

        assertThat(result.found()).containsExactly(springboot);
    }

    @DisplayName("classify: 별칭과 대표 이름(GitHub Actions, githubaction)도 같은 기술로 보고 한 번만 찾는다.")
    @Test
    void classify_findsAliasAndTargetOnce() {
        TechStack githubaction = new TechStack(1L, "githubaction");
        KnownTechStacks known = new KnownTechStacks(
                List.of(githubaction), List.of(new TechStackAlias("githubactions", "githubaction")));

        TechStackClassification result = known.classify(List.of("GitHub Actions", "githubaction"));

        assertThat(result.found()).containsExactly(githubaction);
    }

    @DisplayName("classify: 찾지 못한 같은 이름(Hibernate, hibernate)은 처음 나온 표기 하나만 남긴다.")
    @Test
    void classify_keepsFirstOfSameNotFoundName() {
        KnownTechStacks known = new KnownTechStacks(List.of(), List.of());

        TechStackClassification result = known.classify(List.of("Hibernate", "hibernate"));

        assertThat(result.notFound()).containsExactly("Hibernate");
    }

    @DisplayName("classify: 글자·숫자 없이 기호로만 된 이름(., -, ·, 공백)은 어디에도 넣지 않는다.")
    @Test
    void classify_dropsSymbolOnlyNames() {
        KnownTechStacks known = new KnownTechStacks(List.of(), List.of());

        TechStackClassification result = known.classify(List.of(".", "-", "·", " ", "Hibernate"));

        assertThat(result.notFound()).containsExactly("Hibernate");
    }

    @DisplayName("canonicalize: 기술 목록에 있는 이름(Spring Boot)은 목록의 표기(springboot)로 바꾼다.")
    @Test
    void canonicalize_usesKnownName() {
        KnownTechStacks known = new KnownTechStacks(List.of(new TechStack(1L, "springboot")), List.of());

        List<String> result = known.canonicalize(List.of("Spring Boot"));

        assertThat(result).containsExactly("springboot");
    }

    @DisplayName("canonicalize: 별칭(K8s)은 대표 기술의 이름(kubernetes)으로 바꾼다.")
    @Test
    void canonicalize_usesAliasTargetName() {
        KnownTechStacks known = new KnownTechStacks(
                List.of(new TechStack(1L, "kubernetes")), List.of(new TechStackAlias("k8s", "kubernetes")));

        List<String> result = known.canonicalize(List.of("K8s"));

        assertThat(result).containsExactly("kubernetes");
    }

    @DisplayName("canonicalize: 기술 목록에 없는 이름(Hibernate)은 입력한 표기 그대로 둔다.")
    @Test
    void canonicalize_keepsUnknownName() {
        KnownTechStacks known = new KnownTechStacks(List.of(), List.of());

        List<String> result = known.canonicalize(List.of("Hibernate"));

        assertThat(result).containsExactly("Hibernate");
    }

    @DisplayName("canonicalize: 입력한 순서(Hibernate, Java)를 지킨다.")
    @Test
    void canonicalize_keepsInputOrder() {
        KnownTechStacks known = new KnownTechStacks(List.of(new TechStack(1L, "java")), List.of());

        List<String> result = known.canonicalize(List.of("Hibernate", "Java"));

        assertThat(result).containsExactly("Hibernate", "java");
    }

    @DisplayName("canonicalize: 같은 기술을 가리키는 이름(Java, java)은 하나만 남긴다.")
    @Test
    void canonicalize_keepsSameTechStackOnce() {
        KnownTechStacks known = new KnownTechStacks(List.of(new TechStack(1L, "java")), List.of());

        List<String> result = known.canonicalize(List.of("Java", "java"));

        assertThat(result).containsExactly("java");
    }

    @DisplayName("canonicalize: 글자·숫자 없이 기호로만 된 이름(.)은 버린다.")
    @Test
    void canonicalize_dropsSymbolOnlyName() {
        KnownTechStacks known = new KnownTechStacks(List.of(), List.of());

        List<String> result = known.canonicalize(List.of(".", "Hibernate"));

        assertThat(result).containsExactly("Hibernate");
    }
}
