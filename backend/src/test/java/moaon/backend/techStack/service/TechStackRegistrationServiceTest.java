package moaon.backend.techStack.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import moaon.backend.fixture.Fixtures;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.fixture.ServiceLayerTest;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackRegistration;
import moaon.backend.techStack.domain.TechStackRegistrationStatus;
import moaon.backend.techStack.dto.TechStackRegistrationResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@ServiceLayerTest
class TechStackRegistrationServiceTest {

    @Autowired
    private TechStackRegistrationService techStackRegistrationService;

    @Autowired
    private TechStackRegistrationRepository techStackRegistrationRepository;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @DisplayName("findAll: 등록된 기술(hibernate)에 연결된 글 수(2)를 함께 돌려준다.")
    @Test
    void findAll_withArticleCount() {
        // given
        TechStack hibernate = repositoryHelper.save(new TechStack("hibernate"));
        repositoryHelper.saveArticle(builder -> builder.techStacks(hibernate));
        repositoryHelper.saveArticle(builder -> builder.techStacks(hibernate));
        techStackRegistrationRepository.save(new TechStackRegistration(
                hibernate.getId(), hibernate.getName(), "Hibernate", "https://blog.test/1"));

        // when
        List<TechStackRegistrationResponse> responses = techStackRegistrationService.findAll();

        // then
        assertThat(responses).extracting(TechStackRegistrationResponse::articleCount).containsExactly(2L);
    }

    @DisplayName("findAll: 등록된 기술(hibernate)이 붙은 프로젝트 수(1)를 함께 돌려준다.")
    @Test
    void findAll_withProjectCount() {
        // given
        TechStack hibernate = repositoryHelper.save(new TechStack("hibernate"));
        repositoryHelper.save(Fixtures.projectBuilder().techStacks(hibernate).build());
        techStackRegistrationRepository.save(new TechStackRegistration(
                hibernate.getId(), hibernate.getName(), "Hibernate", "https://blog.test/1"));

        // when
        List<TechStackRegistrationResponse> responses = techStackRegistrationService.findAll();

        // then
        assertThat(responses).extracting(TechStackRegistrationResponse::projectCount).containsExactly(1L);
    }

    @DisplayName("keep: 등록 이력을 유지 상태로 저장한다.")
    @Test
    void keep() {
        // given
        TechStackRegistration registration = techStackRegistrationRepository.save(
                new TechStackRegistration(1L, "hibernate", "Hibernate", "https://blog.test/1"));

        // when
        techStackRegistrationService.keep(registration.getId());

        // then
        assertThat(techStackRegistrationRepository.findById(registration.getId()))
                .get()
                .extracting(TechStackRegistration::getStatus)
                .isEqualTo(TechStackRegistrationStatus.KEPT);
    }

    @DisplayName("keep: 없는 등록 이력이면 예외를 던진다.")
    @Test
    void keep_notFound() {
        assertThatThrownBy(() -> techStackRegistrationService.keep(999L))
                .isInstanceOfSatisfying(CustomException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TECHSTACK_REGISTRATION_NOT_FOUND));
    }
}
