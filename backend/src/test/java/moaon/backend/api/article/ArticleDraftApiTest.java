package moaon.backend.api.article;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import java.net.URL;
import java.util.List;
import java.util.Optional;
import moaon.backend.api.BaseApiTest;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.article.draft.ArticleDraftRepository;
import moaon.backend.article.draft.analysis.AiSummarization;
import moaon.backend.article.draft.analysis.AiSummarizer;
import moaon.backend.article.draft.crawl.ContentFinder;
import moaon.backend.article.draft.crawl.ContentFinders;
import moaon.backend.article.draft.crawl.FinderCrawlResult;
import moaon.backend.article.draft.dto.ArticleDraftAnalyzeResponse;
import moaon.backend.article.draft.dto.ArticleDraftCreateResponse;
import moaon.backend.fixture.Fixtures;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.member.Member;
import moaon.backend.member.service.JwtTokenService;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Import(RepositoryHelper.class)
class ArticleDraftApiTest extends BaseApiTest {

    @Autowired
    private RepositoryHelper repositoryHelper;

    @Autowired
    private ArticleDraftRepository articleDraftRepository;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private ContentFinders contentFinders;

    @MockitoBean
    private AiSummarizer aiSummarizer;

    @DisplayName("POST /articles/drafts : 아티클 초안 생성 API")
    @Test
    void create() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        String token = jwtTokenService.createToken(member.getId());
        ContentFinder finder = mock(ContentFinder.class);
        when(contentFinders.getFinder(any(URL.class))).thenReturn(finder);
        when(finder.crawl(any(URL.class))).thenReturn(new FinderCrawlResult("크롤링한 제목", "크롤링한 본문"));

        // when
        ArticleDraftCreateResponse response = RestAssured.given().log().all()
                .contentType(ContentType.JSON)
                .cookie("token", token)
                .queryParam("url", "https://example.tistory.com/1")
                .when().post("/articles/drafts")
                .then().log().all()
                .statusCode(201)
                .extract().as(ArticleDraftCreateResponse.class);

        // then
        assertAll(
                () -> assertThat(response.title()).isEqualTo("크롤링한 제목"),
                () -> assertThat(articleDraftRepository.findById(response.draftId())).isPresent()
        );
    }

    @DisplayName("POST /articles/drafts/{draftId}/analyze : 아티클 초안 분석 API")
    @Test
    void analyze() {
        // given
        Member member = repositoryHelper.save(new Member(null, "socialId-analyze", "analyze@gmail.com", "name", 0));
        String token = jwtTokenService.createToken(member.getId());
        ArticleDraft draft = articleDraftRepository.save(
                new ArticleDraft(member, "https://example.tistory.com/1", "제목", "본문"));
        repositoryHelper.save(new TechStack("java"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.of(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of("Java", "Hibernate"))));

        // when
        ArticleDraftAnalyzeResponse response = RestAssured.given().log().all()
                .contentType(ContentType.JSON)
                .cookie("token", token)
                .when().post("/articles/drafts/{draftId}/analyze", draft.getId())
                .then().log().all()
                .statusCode(200)
                .extract().as(ArticleDraftAnalyzeResponse.class);

        // then
        assertThat(response).isEqualTo(
                new ArticleDraftAnalyzeResponse("LLM이 만든 요약입니다.", "be", "db", "java", "Hibernate", 19));
    }

    @DisplayName("GET /articles/drafts/quota : 오늘 남은 분석 횟수 조회 API")
    @Test
    void getQuota() {
        // given
        Member member = repositoryHelper.save(new Member(null, "socialId-quota", "quota@gmail.com", "name", 3));
        String token = jwtTokenService.createToken(member.getId());

        // when - then
        RestAssured.given().log().all()
                .cookie("token", token)
                .when().get("/articles/drafts/quota")
                .then().log().all()
                .statusCode(200)
                .body("remainingCount", equalTo(17));
    }
}
