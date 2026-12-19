package moaon.backend.article.draft.service;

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
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URL;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ServiceLayerTest
class ArticleDraftServiceTest {

    @Autowired
    private ArticleDraftService articleDraftService;

    @Autowired
    private ArticleDraftRepository articleDraftRepository;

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

    @DisplayName("초안을 분석하면 분석 결과를 응답하고, 남은 분석 횟수가 하나 줄어든다.")
    @Test
    void analyze() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        int remainingCountBefore = member.getTodayRemainingTokens();
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.of(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of())));

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertAll(
                () -> assertThat(response.summary()).isEqualTo("LLM이 만든 요약입니다."),
                () -> assertThat(response.remainingCount()).isEqualTo(remainingCountBefore - 1)
        );
    }

    @DisplayName("분석 결과의 기술 중 DB에 있는 기술(Java)은 추천으로, 없는 기술(Hibernate)은 새 후보로 나눠 응답한다.")
    @Test
    void analyze_separatesRecommendedAndCandidates() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        repositoryHelper.save(new TechStack("java"));
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.of(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of("Java", "Hibernate"))));

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertAll(
                () -> assertThat(response.techstacks()).isEqualTo("java"),
                () -> assertThat(response.techstackCandidates()).isEqualTo("Hibernate")
        );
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

    @DisplayName("LLM 호출이 실패하면 남은 분석 횟수가 줄지 않는다.")
    @Test
    void analyze_llmFails_keepsRemainingCount() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        int remainingCountBefore = member.getTodayRemainingTokens();
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문")).thenReturn(Optional.empty());

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response.remainingCount()).isEqualTo(remainingCountBefore);
    }

    @DisplayName("다시 분석할 때 LLM 호출이 실패하면, 지난번 분석 결과를 응답한다.")
    @Test
    void analyze_llmFailsOnReanalysis() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문"))
                .thenReturn(Optional.of(new AiSummarization(
                        "지난번 요약", Sector.BE, List.of(Topic.DATABASE), List.of())))
                .thenReturn(Optional.empty());
        articleDraftService.analyze(draft.getId(), member);

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response.summary()).isEqualTo("지난번 요약");
    }

    @DisplayName("다시 분석할 때 LLM 호출이 실패하면, 새 후보는 빈 값으로 응답한다.")
    @Test
    void analyze_llmFailsOnReanalysis_candidatesEmpty() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize("제목", "본문"))
                .thenReturn(Optional.of(new AiSummarization(
                        "지난번 요약", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate"))))
                .thenReturn(Optional.empty());
        articleDraftService.analyze(draft.getId(), member);

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response.techstackCandidates()).isEmpty();
    }

    @DisplayName("남은 분석 횟수가 없으면 LLM을 호출하지 않는다.")
    @Test
    void analyze_noRemainingCount_doesNotCallLlm() {
        // given
        Member member = repositoryHelper.save(memberWithNoRemainingCount());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));

        // when
        articleDraftService.analyze(draft.getId(), member);

        // then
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

    private Member memberWithNoRemainingCount() {
        int dailyAnalysisLimit = 20;
        return new Member(null, "socialId", "abc@gmail.com", "name", dailyAnalysisLimit);
    }
}
