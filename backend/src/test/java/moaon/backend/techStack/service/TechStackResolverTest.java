package moaon.backend.techStack.service;

import moaon.backend.techStack.TechStackAliasRepository;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackClassification;
import moaon.backend.techStack.domain.TechStackRegistration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TechStackResolverTest {

    private static final String ARTICLE_URL = "https://blog.test/1";

    private final TechStackRepository techStackRepository = mock(TechStackRepository.class);
    private final TechStackAliasRepository techStackAliasRepository = mock(TechStackAliasRepository.class);
    private final TechStackRegistrationRepository techStackRegistrationRepository =
            mock(TechStackRegistrationRepository.class);
    private final TechStackResolver resolver =
            new TechStackResolver(techStackRepository, techStackAliasRepository, techStackRegistrationRepository);

    @BeforeEach
    void setUp() {
        // 저장하면 id가 붙은 기술을 돌려준다.
        when(techStackRepository.save(any())).thenAnswer(invocation -> {
            String name = invocation.<TechStack>getArgument(0).getName();
            return new TechStack(7L, name);
        });
    }

    @DisplayName("resolve: 정규화 후 존재하는 이름을 TechStack으로 변환한다.")
    @Test
    void resolve() {
        TechStack java = new TechStack("java");
        when(techStackRepository.findByName("java")).thenReturn(Optional.of(java));

        List<TechStack> result = resolver.resolve(List.of("Java"));

        assertThat(result).containsExactly(java);
    }

    @DisplayName("resolve: 없는 이름(unknownTech)은 결과에 담지 않는다.")
    @Test
    void resolve_skipsUnknownName() {
        TechStack java = new TechStack("java");
        when(techStackRepository.findByName("java")).thenReturn(Optional.of(java));
        when(techStackRepository.findByName("unknowntech")).thenReturn(Optional.empty());

        List<TechStack> result = resolver.resolve(List.of("Java", "unknownTech"));

        assertThat(result).containsExactly(java);
    }

    @DisplayName("classify: DB에 있는 기술(Java)은 찾은 기술로 나눈다.")
    @Test
    void classify_findsKnownTechStack() {
        // given
        TechStack java = new TechStack(1L, "java");
        when(techStackRepository.findAll()).thenReturn(List.of(java));

        // when
        TechStackClassification classification = resolver.classify(List.of("Java"));

        // then
        assertThat(classification.found()).containsExactly(java);
    }

    @DisplayName("classify: DB에 없는 이름(Hibernate)은 입력한 표기 그대로 찾지 못한 이름으로 나눈다.")
    @Test
    void classify_unknownNameAsNotFound() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of());

        // when
        TechStackClassification classification = resolver.classify(List.of("Hibernate"));

        // then
        assertThat(classification.notFound()).containsExactly("Hibernate");
    }

    @DisplayName("canonicalize: DB에 저장된 기술 목록으로 이름(Spring Boot)을 기술의 표기(springboot)로 바꾼다.")
    @Test
    void canonicalize() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(1L, "springboot")));

        // when
        List<String> result = resolver.canonicalize(List.of("Spring Boot"));

        // then
        assertThat(result).containsExactly("springboot");
    }

    @DisplayName("register: 이름(Hibernate)을 hibernate로 등록한다.")
    @Test
    void register() {
        // when
        resolver.register(List.of("Hibernate"), ARTICLE_URL);

        // then
        ArgumentCaptor<TechStack> saved = ArgumentCaptor.forClass(TechStack.class);
        verify(techStackRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("hibernate");
    }

    @DisplayName("register: 이름(Hibernate)을 등록하면 등록한 기술, 입력한 표기, 글 주소를 등록 이력으로 남긴다.")
    @Test
    void register_recordsRegistration() {
        // when
        resolver.register(List.of("Hibernate"), ARTICLE_URL);

        // then
        ArgumentCaptor<TechStackRegistration> recorded = ArgumentCaptor.forClass(TechStackRegistration.class);
        verify(techStackRegistrationRepository).save(recorded.capture());
        TechStackRegistration registration = recorded.getValue();
        assertAll(
                () -> assertThat(registration.getTechStackId()).isEqualTo(7L),
                () -> assertThat(registration.getRawName()).isEqualTo("Hibernate"),
                () -> assertThat(registration.getArticleUrl()).isEqualTo(ARTICLE_URL)
        );
    }

    @DisplayName("register: 등록한 기술(hibernate)을 결과로 돌려준다.")
    @Test
    void register_returnsRegisteredTechStack() {
        // when
        List<TechStack> result = resolver.register(List.of("Hibernate"), ARTICLE_URL);

        // then
        assertThat(result).extracting(TechStack::getId).containsExactly(7L);
    }
}
