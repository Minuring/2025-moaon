package moaon.backend.article.draft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URL;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.article.draft.ArticleDraftRepository;
import moaon.backend.article.draft.client.AiSummarization;
import moaon.backend.article.draft.client.AiSummarizer;
import moaon.backend.article.draft.client.ContentFinder;
import moaon.backend.article.draft.client.ContentFinders;
import moaon.backend.article.draft.client.FinderCrawlResult;
import moaon.backend.article.draft.dto.ArticleDraftAnalyzeResponse;
import moaon.backend.fixture.Fixtures;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.fixture.ServiceLayerTest;
import moaon.backend.member.Member;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ServiceLayerTest
class ArticleDraftServiceTransactionTest {

    @Autowired
    private ArticleDraftService articleDraftService;

    @Autowired
    private ArticleDraftRepository articleDraftRepository;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @MockitoBean
    private AiSummarizer aiSummarizer;

    @MockitoBean
    private ContentFinders contentFinders;

    @MockitoBean
    private TechStackResolver techStackResolver;

    @DisplayName("create: 글(https://blog.test/1)을 크롤링하는 동안에는 트랜잭션을 열지 않는다.")
    @Test
    void create_crawlsOutsideTransaction() throws Exception {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        AtomicBoolean crawledInTransaction = new AtomicBoolean(true);
        ContentFinder finder = mock(ContentFinder.class);
        when(contentFinders.getFinder(any(URL.class))).thenReturn(finder);
        when(finder.crawl(any(URL.class))).thenAnswer(invocation -> {
            crawledInTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return new FinderCrawlResult("제목", "본문");
        });

        // when
        articleDraftService.create("https://blog.test/1", member);

        // then
        assertThat(crawledInTransaction).isFalse();
    }

    @DisplayName("analyze: 초안(제목, 본문)을 AI 요약기에 넘겨 요약하는 동안에는 트랜잭션을 열지 않는다.")
    @Test
    void analyze_summarizesOutsideTransaction() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        AtomicBoolean summarizedInTransaction = new AtomicBoolean(true);
        when(aiSummarizer.summarize(any(), any(), any())).thenAnswer(invocation -> {
            summarizedInTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return AiSummarization.nothing();
        });

        // when
        articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(summarizedInTransaction).isFalse();
    }

    @DisplayName("analyze: 분석한 새 기술 스택(Hibernate)은 분석 결과를 저장하는 트랜잭션 밖에서 해석·등록한다.")
    @Test
    void analyze_resolvesTechStacksOutsideTransaction() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate")));
        AtomicBoolean resolvedInTransaction = new AtomicBoolean(true);
        when(techStackResolver.resolveOrRegister(any(), any(), any())).thenAnswer(invocation -> {
            resolvedInTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return List.of(new TechStack(1L, "hibernate"));
        });

        // when
        articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(resolvedInTransaction).isFalse();
    }

    @DisplayName("analyze: 요약 결과가 없으면 빈 분석 결과(topics=\"\", techstacks=\"\")와 차감되지 않은 남은 횟수(20)를 응답한다.")
    @Test
    void analyze_respondsWithoutAnalysisOutsideTransaction() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(AiSummarization.nothing());

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response).isEqualTo(new ArticleDraftAnalyzeResponse("", "", "", "", 20));
    }

    @DisplayName("analyze: 오늘 분석 횟수가 0회인 사용자가 분석에 성공하면 차감된 남은 횟수(19)를 응답한다.")
    @Test
    void analyze_respondsDecreasedRemainingCount() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of()));

        // when
        ArticleDraftAnalyzeResponse response = articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(response.remainingCount()).isEqualTo(19);
    }

    @DisplayName("analyze: 분석 결과의 요약(LLM이 만든 요약입니다.)을 초안에 저장한다.")
    @Test
    void analyze_persistsAnalysis() {
        // given
        Member member = repositoryHelper.save(Fixtures.anyMember());
        ArticleDraft draft = articleDraftRepository.save(new ArticleDraft(member, "https://blog.test/1", "제목", "본문"));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(new AiSummarization(
                "LLM이 만든 요약입니다.", Sector.BE, List.of(Topic.DATABASE), List.of()));

        // when
        articleDraftService.analyze(draft.getId(), member);

        // then
        assertThat(articleDraftRepository.findById(draft.getId()))
                .get()
                .extracting(ArticleDraft::getAnalyzedSummary)
                .isEqualTo("LLM이 만든 요약입니다.");
    }
}
