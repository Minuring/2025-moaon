package moaon.backend.techStack.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.restassured.RestAssured;
import java.util.List;
import moaon.backend.api.BaseApiTest;
import moaon.backend.fixture.DatabaseCleanupExtension;
import moaon.backend.techStack.TechStackRepository;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.dto.TechStackResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;

@ExtendWith(DatabaseCleanupExtension.class)
class TechStackApiControllerTest extends BaseApiTest {

    @Autowired
    private TechStackRepository techStackRepository;

    @DisplayName("GET /admin/api/tech-stacks?name=oauth: 이름에 oauth가 들어간 기술을 찾는다")
    @Test
    void search() {
        // given
        TechStack oauth2 = techStackRepository.save(new TechStack("oauth2"));
        TechStack oauth20 = techStackRepository.save(new TechStack("oauth20"));
        techStackRepository.save(new TechStack("java"));

        // when
        List<TechStackResponse> responses = RestAssured.given().log().all()
                .queryParam("name", "oauth")
                .when().get("/admin/api/tech-stacks")
                .then().log().all()
                .statusCode(200)
                .extract().jsonPath().getList(".", TechStackResponse.class);

        // then
        assertThat(responses)
                .extracting(TechStackResponse::id, TechStackResponse::name)
                .containsExactlyInAnyOrder(tuple(oauth2.getId(), "oauth2"), tuple(oauth20.getId(), "oauth20"));
    }
}
