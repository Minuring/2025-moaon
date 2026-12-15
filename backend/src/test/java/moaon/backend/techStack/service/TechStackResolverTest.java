package moaon.backend.techStack.service;

import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.techStack.TechStackAliasRepository;
import moaon.backend.techStack.TechStackRegistrar;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackAlias;
import moaon.backend.techStack.domain.TechStackRegistration;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TechStackResolverTest {

    private final TechStackRepository techStackRepository = Mockito.mock(TechStackRepository.class);
    private final TechStackRegistrationRepository techStackRegistrationRepository =
            Mockito.mock(TechStackRegistrationRepository.class);
    private final TechStackAliasRepository techStackAliasRepository = Mockito.mock(TechStackAliasRepository.class);
    private final TechStackResolver resolver = new TechStackResolver(
            techStackRepository, techStackAliasRepository,
            new TechStackRegistrar(techStackRepository, techStackRegistrationRepository));

    @DisplayName("resolve: 정규화 후 존재하는 이름을 TechStack으로 변환한다.")
    @Test
    void resolve() {
        TechStack java = new TechStack("java");
        when(techStackRepository.findByName("java")).thenReturn(Optional.of(java));

        List<TechStack> result = resolver.resolve(List.of("Java"));

        assertThat(result).containsExactly(java);
    }

    @DisplayName("resolve: 존재하지 않는 이름에 대해서는 예외를 발생시킨다.")
    @Test
    void resolve_filtersUnknownNames() {
        TechStack java = new TechStack("java");
        when(techStackRepository.findByName("java")).thenReturn(Optional.of(java));
        when(techStackRepository.findByName("unknownTech")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.resolve(List.of("Java", "unkownTech")))
                .isInstanceOf(CustomException.class);
    }

    @DisplayName("resolveOrRegister: 대소문자·공백·기호만 다른 이름(Spring Boot, Node.js)은 DB의 springboot, nodejs로 매칭한다.")
    @Test
    void resolveOrRegister_matchesIgnoringCaseAndSymbols() {
        // given
        TechStack springboot = new TechStack(1L, "springboot");
        TechStack nodejs = new TechStack(2L, "nodejs");
        when(techStackRepository.findAll()).thenReturn(List.of(springboot, nodejs));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Spring Boot", "Node.js"), 10L, "https://blog.test/1");

        // then
        assertThat(result).containsExactly(springboot, nodejs);
        verify(techStackRepository, never()).save(any());
    }

    @DisplayName("resolveOrRegister: DB 별칭 표에 등록된 별칭(GitHub Actions, React Query, C++)은 DB의 githubAction, tanstackQuery, cpp로 매칭한다.")
    @Test
    void resolveOrRegister_matchesAlias() {
        // given
        when(techStackAliasRepository.findAll()).thenReturn(List.of(
                new TechStackAlias("githubactions", "githubaction"),
                new TechStackAlias("reactquery", "tanstackquery"),
                new TechStackAlias("c++", "cpp")));
        TechStack githubAction = new TechStack(1L, "githubAction");
        TechStack tanstackQuery = new TechStack(2L, "tanstackQuery");
        TechStack cpp = new TechStack(3L, "cpp");
        TechStack c = new TechStack(4L, "c");
        when(techStackRepository.findAll()).thenReturn(List.of(githubAction, tanstackQuery, cpp, c));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("GitHub Actions", "React Query", "C++"), 10L, "https://blog.test/1");

        // then
        assertThat(result).containsExactly(githubAction, tanstackQuery, cpp);
    }

    @DisplayName("resolveOrRegister: 이름 일부만 같은 기술(java와 javascript)은 매칭하지 않고 새로 등록한다.")
    @Test
    void resolveOrRegister_doesNotMatchPartialName() {
        // given
        TechStack javascript = new TechStack(1L, "javascript");
        when(techStackRepository.findAll()).thenReturn(List.of(javascript));
        when(techStackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Java"), 10L, "https://blog.test/1");

        // then
        assertThat(result).extracting(TechStack::getName).containsExactly("java");
    }

    @DisplayName("resolveOrRegister: DB에 없는 기술(Hibernate)은 정규화한 이름(hibernate)으로 등록한다.")
    @Test
    void resolveOrRegister_registersUnknownName() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of());
        when(techStackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Hibernate"), 10L, "https://blog.test/1");

        // then
        assertThat(result).extracting(TechStack::getName).containsExactly("hibernate");
        verify(techStackRepository).save(any());
    }

    @DisplayName("resolveOrRegister: DB에 없는 점이 든 기술(Next.js)은 기존 이름(nodejs)처럼 점을 뺀 nextjs로 등록한다.")
    @Test
    void resolveOrRegister_registersNameWithoutDots() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(1L, "nodejs")));
        when(techStackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Next.js"), 10L, "https://blog.test/1");

        // then
        assertThat(result).extracting(TechStack::getName).containsExactly("nextjs");
    }

    @DisplayName("resolveOrRegister: 같은 기술로 매칭되는 이름(Spring Boot, springboot)은 하나로 합친다.")
    @Test
    void resolveOrRegister_deduplicates() {
        // given
        TechStack springboot = new TechStack(1L, "springboot");
        when(techStackRepository.findAll()).thenReturn(List.of(springboot));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Spring Boot", "springboot"), 10L, "https://blog.test/1");

        // then
        assertThat(result).containsExactly(springboot);
    }

    @DisplayName("resolveOrRegister: 응답에 두 번 나온 새 기술(Hibernate, hibernate)은 한 번만 등록한다.")
    @Test
    void resolveOrRegister_registersOnceForDuplicatedUnknownName() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of());
        when(techStackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Hibernate", "hibernate"), 10L, "https://blog.test/1");

        // then
        assertThat(result).extracting(TechStack::getName).containsExactly("hibernate");
        verify(techStackRepository, Mockito.times(1)).save(any());
    }

    @DisplayName("resolveOrRegister: 초안(id=10)을 분석하다 새 기술(Hibernate)을 등록하면 초안 id·URL과 등록된 기술 id·이름, LLM이 쓴 원래 표기(Hibernate)를 이력으로 남긴다.")
    @Test
    void resolveOrRegister_recordsRegistration() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of());
        when(techStackRepository.save(any())).thenReturn(new TechStack(7L, "hibernate"));
        ArgumentCaptor<TechStackRegistration> captor = ArgumentCaptor.forClass(TechStackRegistration.class);

        // when
        resolver.resolveOrRegister(List.of("Hibernate"), 10L, "https://blog.test/1");

        // then
        verify(techStackRegistrationRepository).save(captor.capture());
        TechStackRegistration registration = captor.getValue();
        assertAll(
                () -> assertThat(registration.getArticleDraftId()).isEqualTo(10L),
                () -> assertThat(registration.getArticleDraftUrl()).isEqualTo("https://blog.test/1"),
                () -> assertThat(registration.getTechStackId()).isEqualTo(7L),
                () -> assertThat(registration.getTechStackName()).isEqualTo("hibernate"),
                () -> assertThat(registration.getRawName()).isEqualTo("Hibernate")
        );
    }

    @DisplayName("resolveOrRegister: DB에 이미 있는 기술(springboot)로 매칭되면 등록 이력을 남기지 않는다.")
    @Test
    void resolveOrRegister_doesNotRecordMatchedName() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(1L, "springboot")));

        // when
        resolver.resolveOrRegister(List.of("Spring Boot"), 10L, "https://blog.test/1");

        // then
        verify(techStackRegistrationRepository, never()).save(any());
    }

    @DisplayName("resolveOrRegister: 새 기술(Hibernate)을 저장할 때 다른 분석이 먼저 등록해 유니크 제약을 위반하면 이미 등록된 hibernate를 쓰고 등록 이력은 남기지 않는다.")
    @Test
    void resolveOrRegister_usesConcurrentlyRegisteredName() {
        // given
        TechStack hibernate = new TechStack(7L, "hibernate");
        when(techStackRepository.findAll()).thenReturn(List.of());
        when(techStackRepository.save(any())).thenThrow(new DataIntegrityViolationException("UK_tech_stack_name"));
        when(techStackRepository.findByName("hibernate")).thenReturn(Optional.of(hibernate));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("Hibernate"), 10L, "https://blog.test/1");

        // then
        assertThat(result).containsExactly(hibernate);
        verify(techStackRegistrationRepository, never()).save(any());
    }

    @DisplayName("resolveOrRegister: 글자·숫자 없이 기호로만 된 이름(., -, ·, 공백)은 기술 스택이 아니므로 건너뛰고 Hibernate만 등록한다.")
    @Test
    void resolveOrRegister_skipsSymbolOnlyNames() {
        // given
        when(techStackRepository.findAll()).thenReturn(List.of());
        when(techStackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        List<TechStack> result = resolver.resolveOrRegister(
                List.of(".", "-", "·", " ", "Hibernate"), 10L, "https://blog.test/1");

        // then
        assertThat(result).extracting(TechStack::getName).containsExactly("hibernate");
        verify(techStackRepository, Mockito.times(1)).save(any());
    }

    @DisplayName("resolveOrRegister: 별칭(oauth20 → oauth2)이 있으면 이미 따로 등록된 oauth20 행이 있어도 OAuth 2.0을 대표 기술 oauth2로 매칭한다.")
    @Test
    void resolveOrRegister_prefersAliasTargetOverRegisteredAliasRow() {
        // given
        TechStack oauth20 = new TechStack(9L, "oauth20");
        TechStack oauth2 = new TechStack(3L, "oauth2");
        when(techStackRepository.findAll()).thenReturn(List.of(oauth20, oauth2));
        when(techStackAliasRepository.findAll()).thenReturn(List.of(new TechStackAlias("oauth20", "oauth2")));

        // when
        List<TechStack> result = resolver.resolveOrRegister(List.of("OAuth 2.0"), 10L, "https://blog.test/1");

        // then
        assertThat(result).containsExactly(oauth2);
        verify(techStackRepository, never()).save(any());
    }
}
