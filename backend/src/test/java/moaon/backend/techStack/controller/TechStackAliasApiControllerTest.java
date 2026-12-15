package moaon.backend.techStack.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import java.util.Map;
import moaon.backend.api.BaseApiTest;
import moaon.backend.fixture.DatabaseCleanupExtension;
import moaon.backend.techStack.TechStackAliasRepository;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.domain.TechStackAlias;
import moaon.backend.techStack.domain.TechStackRegistration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;

@ExtendWith(DatabaseCleanupExtension.class)
class TechStackAliasApiControllerTest extends BaseApiTest {

    @Autowired
    private TechStackRepository techStackRepository;

    @Autowired
    private TechStackAliasRepository techStackAliasRepository;

    @Autowired
    private TechStackRegistrationRepository techStackRegistrationRepository;

    @DisplayName("POST /admin/api/tech-stacks/aliases: 등록 이력에 있는 기술(oauth20)을 기존 기술(oauth2)과 같은 기술로 묶는다")
    @Test
    void create() {
        // given
        techStackRepository.save(new TechStack("oauth2"));
        TechStack registered = techStackRepository.save(new TechStack("oauth20"));
        techStackRegistrationRepository.save(new TechStackRegistration(
                registered.getId(), "oauth20", "OAuth 2.0", 10L, "https://blog.test/1"));

        // when
        RestAssured.given().log().all()
                .contentType(ContentType.JSON)
                .body(Map.of("aliasName", "oauth20", "targetName", "oauth2"))
                .when().post("/admin/api/tech-stacks/aliases")
                .then().log().all()
                .statusCode(201);

        // then
        assertThat(techStackAliasRepository.findAll())
                .extracting(TechStackAlias::getAliasKey, TechStackAlias::getTargetKey)
                .contains(tuple("oauth20", "oauth2"));
    }
}
