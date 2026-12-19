package moaon.backend.techStack.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.search.ElasticSearchService;
import moaon.backend.techStack.ArticleTechStackRepository;
import moaon.backend.techStack.ProjectTechStackRepository;
import moaon.backend.techStack.TechStackAliasRepository;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackAlias;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.dao.DataIntegrityViolationException;

class TechStackAliasServiceTest {

    private final TechStackRepository techStackRepository = Mockito.mock(TechStackRepository.class);
    private final TechStackAliasRepository techStackAliasRepository = Mockito.mock(TechStackAliasRepository.class);
    private final TechStackRegistrationRepository techStackRegistrationRepository =
            Mockito.mock(TechStackRegistrationRepository.class);
    private final TechStackAliasService service = new TechStackAliasService(
            techStackRepository,
            techStackAliasRepository,
            techStackRegistrationRepository,
            Mockito.mock(ArticleTechStackRepository.class),
            Mockito.mock(ProjectTechStackRepository.class),
            Mockito.mock(ElasticSearchService.class));

    @DisplayName("create: 등록 이력에 있는 기술(oauth20)을 기존 기술(OAuth2)과 같은 기술로 묶으면 매칭 키 oauth20 → oauth2 별칭을 저장한다.")
    @Test
    void create() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("oauth20")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(3L, "oauth2"), new TechStack(9L, "oauth20")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of());
        ArgumentCaptor<TechStackAlias> captor = ArgumentCaptor.forClass(TechStackAlias.class);

        // when
        service.create("oauth20", "OAuth2");

        // then
        verify(techStackAliasRepository).save(captor.capture());
        assertAll(
                () -> assertThat(captor.getValue().getAliasKey()).isEqualTo("oauth20"),
                () -> assertThat(captor.getValue().getTargetKey()).isEqualTo("oauth2")
        );
    }

    @DisplayName("create: 대상 이름이 별칭(React Query → tanstackquery)이면 별칭이 가리키는 대표 기술(tanstackquery)로 묶는다.")
    @Test
    void create_followsTargetAlias() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("rquery")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(2L, "tanstackQuery")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of(new TechStackAlias("reactquery", "tanstackquery")));
        ArgumentCaptor<TechStackAlias> captor = ArgumentCaptor.forClass(TechStackAlias.class);

        // when
        service.create("rquery", "React Query");

        // then
        verify(techStackAliasRepository).save(captor.capture());
        assertThat(captor.getValue().getTargetKey()).isEqualTo("tanstackquery");
    }

    @DisplayName("create: 등록 이력에 없는 기술(java)을 다른 기술(javascript)로 묶으려 하면 등록 이력에 없는 기술이라는 예외를 던진다.")
    @Test
    void create_notRegistered() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("java")).thenReturn(false);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(1L, "java"), new TechStack(2L, "javascript")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of());

        // when - then
        assertThatThrownBy(() -> service.create("java", "javascript"))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_ALIAS_NOT_REGISTERED));
        verify(techStackAliasRepository, never()).save(any());
    }

    @DisplayName("create: DB에 없는 기술(svelte)로 묶으려 하면 기술 스택을 찾을 수 없다는 예외를 던진다.")
    @Test
    void create_unknownTarget() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("oauth20")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(9L, "oauth20")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of());

        // when - then
        assertThatThrownBy(() -> service.create("oauth20", "svelte"))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_NOT_FOUND));
        verify(techStackAliasRepository, never()).save(any());
    }

    @DisplayName("create: 이미 별칭(oauth20 → oauth2)인 이름(oauth20)을 다른 기술(oauth)로 다시 묶으려 하면 중복 별칭 예외를 던진다.")
    @Test
    void create_alreadyAlias() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("oauth20")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(3L, "oauth2"), new TechStack(4L, "oauth")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of(new TechStackAlias("oauth20", "oauth2")));

        // when - then
        assertThatThrownBy(() -> service.create("oauth20", "oauth"))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_ALIAS_DUPLICATED));
        verify(techStackAliasRepository, never()).save(any());
    }

    @DisplayName("create: 이름(oauth20)을 같은 매칭 키 oauth20의 기술(OAuth 2.0)로 묶으려 하면 자기 자신 별칭 예외를 던진다.")
    @Test
    void create_selfAlias() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("oauth20")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(9L, "oauth20")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of());

        // when - then
        assertThatThrownBy(() -> service.create("oauth20", "OAuth 2.0"))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_ALIAS_SELF));
        verify(techStackAliasRepository, never()).save(any());
    }

    @DisplayName("create: 다른 별칭(oauth20 → oauth2)이 가리키는 대표 기술(oauth2)을 다른 기술(oauth)의 별칭으로 만들려 하면 중복 별칭 예외를 던진다.")
    @Test
    void create_aliasTargetAsAlias() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("oauth2")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(3L, "oauth2"), new TechStack(4L, "oauth")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of(new TechStackAlias("oauth20", "oauth2")));

        // when - then
        assertThatThrownBy(() -> service.create("oauth2", "oauth"))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_ALIAS_DUPLICATED));
        verify(techStackAliasRepository, never()).save(any());
    }

    @DisplayName("create: 동시에 같은 별칭(oauth20)이 먼저 저장돼 유니크 제약 위반이 나면 중복 별칭 예외를 던진다.")
    @Test
    void create_concurrentDuplicate() {
        // given
        when(techStackRegistrationRepository.existsByTechStackName("oauth20")).thenReturn(true);
        when(techStackRepository.findAll()).thenReturn(List.of(new TechStack(3L, "oauth2"), new TechStack(9L, "oauth20")));
        when(techStackAliasRepository.findAll()).thenReturn(List.of());
        when(techStackAliasRepository.save(any())).thenThrow(new DataIntegrityViolationException("Duplicate entry 'oauth20'"));

        // when - then
        assertThatThrownBy(() -> service.create("oauth20", "OAuth2"))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_ALIAS_DUPLICATED));
    }
}
