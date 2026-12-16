package moaon.backend.article.draft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URL;
import java.util.List;
import java.util.Optional;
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
import moaon.backend.fixture.Fixtures;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.fixture.ServiceLayerTest;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.member.Member;
import moaon.backend.techStack.TechStackRegistrationRepository;
import moaon.backend.techStack.domain.TechStackRegistration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ServiceLayerTest
class ArticleDraftServiceTest {

    @Autowired
    private ArticleDraftService articleDraftService;

    @Autowired
    private ArticleDraftRepository articleDraftRepository;

    @Autowired
    private TechStackRegistrationRepository techStackRegistrationRepository;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @MockitoBean
    private ContentFinders contentFinders;

    @MockitoBean
    private AiSummarizer aiSummarizer;

    @DisplayName("크롤링한 제목과 본문을 초안으로 저장한다.")
    @Test
    void create() throws Exception {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        URL url = new URL("https://blog.test/1");
        ContentFinder finder = mock(ContentFinder.class);
        when(contentFinders.getFinder(url)).thenReturn(finder);
        when(finder.crawl(url)).thenReturn(new FinderCrawlResult("제목", "본문"));

        // when
        Long draftId = articleDraftService.create("https://blog.test/1", member).getId();

        // then
        ArticleDraft draft = articleDraftRepository.getById(draftId);
        assertAll(
                () -> assertThat(draft.getUrl()).isEqualTo("https://blog.test/1"),
                () -> assertThat(draft.getCrawledTitle()).isEqualTo("제목"),
                () -> assertThat(draft.getCrawledContent()).isEqualTo("본문")
        );
    }

    @DisplayName("오늘 분석한 적 없는 사용자가 초안을 분석하면 분석 결과와 남은 횟수 19를 응답한다.")
    @Test
    void analyze() {
        // given
        Member member = repositoryHelper.save(new Member(null, "socialId", "abc@gmail.com", "name", 0));
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.of(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate"))));

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response).isEqualTo(
                new ArticleDraftAnalyzeResponse("LLM이 만든 요약입니다.", "be", "db", "hibernate", 19));
    }

    @DisplayName("분석한 요약을 초안에 저장한다.")
    @Test
    void analyze_persistsSummary() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.of(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of())));

        // when
        articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(articleDraftRepository.getById(draft.getId()).getAnalyzedSummary())
                .isEqualTo("LLM이 만든 요약입니다.");
    }

    @DisplayName("분석하다 처음 나온 기술 스택(Hibernate)을 등록하면 초안의 id와 URL을 등록 이력에 남긴다.")
    @Test
    void analyze_recordsTechStackRegistration() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.of(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate"))));

        // when
        articleDraftService.analyze(draft.getId(), member);

        // then
        List<TechStackRegistration> registrations = techStackRegistrationRepository.findAll();
        assertAll(
                () -> assertThat(registrations).extracting(TechStackRegistration::getArticleDraftId)
                        .containsExactly(draft.getId()),
                () -> assertThat(registrations).extracting(TechStackRegistration::getArticleDraftUrl)
                        .containsExactly("https://blog.test/1")
        );
    }

    @DisplayName("요약 결과가 없으면 빈 분석 결과와 차감되지 않은 남은 횟수 20을 응답한다.")
    @Test
    void analyze_withoutSummarization() {
        // given
        Member member = repositoryHelper.save(new Member(null, "socialId", "abc@gmail.com", "name", 0));
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.empty());

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response).isEqualTo(new ArticleDraftAnalyzeResponse("", "", "", "", 20));
    }

    @DisplayName("요약 결과가 없으면 앞서 분석해 저장한 결과(예전 요약)를 그대로 응답한다.")
    @Test
    void analyze_withoutSummarizationAfterAnalysis() {
        // given
        Member member = repositoryHelper.save(new Member(null, "socialId", "abc@gmail.com", "name", 0));
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문"))
                .thenReturn(Optional.of(new AiSummarization(
                        "예전 요약", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate"))))
                .thenReturn(Optional.empty());
        articleDraftService.analyze(draft.getId(), member);

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response).isEqualTo(new ArticleDraftAnalyzeResponse("예전 요약", "be", "db", "hibernate", 19));
    }

    @DisplayName("오늘 이미 20번 분석한 사용자는 LLM을 호출하지 않고 빈 분석 결과와 남은 횟수 0을 응답한다.")
    @Test
    void analyze_crawlCountOvered() {
        // given
        Member member = repositoryHelper.save(new Member(null, "socialId", "abc@gmail.com", "name", 20));
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response).isEqualTo(new ArticleDraftAnalyzeResponse("", "", "", "", 0));
        verify(aiSummarizer, never()).summarize(any(), any());
    }

    @DisplayName("다른 사용자의 초안을 분석하면 LLM을 호출하지 않고 예외가 발생한다.")
    @Test
    void analyze_notOwner() {
        // given
        Member owner = repositoryHelper.save(Fixtures.anyMember());
        Member otherMember = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(owner, "https://blog.test/1", "제목", "본문"));

        // when - then
        assertThatThrownBy(() -> articleDraftService.analyze(draft.getId(), otherMember))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNAUTHORIZED_MEMBER);
        verify(aiSummarizer, never()).summarize(any(), any());
    }

    @DisplayName("존재하지 않는 초안(id=999)을 분석하면 예외가 발생한다.")
    @Test
    void analyze_notFound() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());

        // when - then
        assertThatThrownBy(() -> articleDraftService.analyze(999L, member))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ARTICLE_DRAFT_NOT_FOUND);
    }
}
