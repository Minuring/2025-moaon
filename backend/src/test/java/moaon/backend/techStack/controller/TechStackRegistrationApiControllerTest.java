package moaon.backend.techStack.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

import io.restassured.RestAssured;
import java.util.List;
import moaon.backend.api.BaseApiTest;
import moaon.backend.fixture.DatabaseCleanupExtension;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.domain.TechStackRegistration;
import moaon.backend.techStack.domain.TechStackRegistrationStatus;
import moaon.backend.techStack.dto.TechStackRegistrationResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;

@ExtendWith(DatabaseCleanupExtension.class)
class TechStackRegistrationApiControllerTest extends BaseApiTest {

    @Autowired
    private TechStackRegistrationRepository techStackRegistrationRepository;

    @DisplayName("GET /admin/api/tech-stacks/registrations: 새 기술 스택 등록 이력을 최신순으로 조회한다")
    @Test
    void list() {
        // given
        techStackRegistrationRepository.save(new TechStackRegistration(1L, "hibernate", "Hibernate", "https://blog.test/1"));
        techStackRegistrationRepository.save(new TechStackRegistration(2L, "querydsl", "QueryDSL", "https://blog.test/2"));

        // when
        List<TechStackRegistrationResponse> responses = RestAssured.given().log().all()
                .when().get("/admin/api/tech-stacks/registrations")
                .then().log().all()
                .statusCode(200)
                .extract().jsonPath().getList(".", TechStackRegistrationResponse.class);

        // then
        assertAll(
                () -> assertThat(responses).extracting(TechStackRegistrationResponse::techStackName)
                        .containsExactly("querydsl", "hibernate"),
                () -> assertThat(responses.get(0).techStackId()).isEqualTo(2L),
                () -> assertThat(responses.get(0).rawName()).isEqualTo("QueryDSL"),
                () -> assertThat(responses.get(0).articleUrl()).isEqualTo("https://blog.test/2"),
                () -> assertThat(responses.get(0).createdAt()).isNotNull()
        );
    }

    @DisplayName("POST /admin/api/tech-stacks/registrations/{id}/keep: 등록 이력을 유지 상태로 바꾼다")
    @Test
    void keep() {
        // given
        TechStackRegistration registration = techStackRegistrationRepository.save(
                new TechStackRegistration(1L, "hibernate", "Hibernate", "https://blog.test/1"));

        // when
        RestAssured.given().log().all()
                .when().post("/admin/api/tech-stacks/registrations/{id}/keep", registration.getId())
                .then().log().all()
                .statusCode(204);

        // then
        assertThat(techStackRegistrationRepository.findById(registration.getId()))
                .get()
                .extracting(TechStackRegistration::getStatus)
                .isEqualTo(TechStackRegistrationStatus.KEPT);
    }
}
