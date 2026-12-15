package moaon.backend.article.draft.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.article.draft.ArticleDraftRepository;
import moaon.backend.article.draft.client.AiSummarization;
import moaon.backend.article.draft.client.AiSummarizer;
import moaon.backend.article.draft.client.ContentFinders;
import moaon.backend.article.draft.dto.ArticleDraftAnalyzeResponse;
import moaon.backend.member.Member;
import moaon.backend.member.service.MemberService;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

class ArticleDraftServiceTest {

    private final ArticleDraftRepository articleDraftRepository = mock(ArticleDraftRepository.class);
    private final AiSummarizer aiSummarizer = mock(AiSummarizer.class);
    private final TechStackResolver techStackResolver = mock(TechStackResolver.class);
    private final ArticleDraftService service = new ArticleDraftService(
            articleDraftRepository, mock(ContentFinders.class), aiSummarizer, techStackResolver,
            mock(MemberService.class), mock(PlatformTransactionManager.class));

    @Test
    @DisplayName("분석한 기술 스택 이름(Hibernate)은 등록까지 하는 해석 결과(hibernate)로 초안에 반영한다.")
    void analyze_appliesRegisteredTechStacks() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "name", 0);
        ArticleDraft draft = new ArticleDraft(member, "https://blog.test/1", "제목", "본문");
        when(articleDraftRepository.findById(10L)).thenReturn(Optional.of(draft));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(new AiSummarization(
                "요약", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate")));
        when(techStackResolver.resolveOrRegister(eq(List.of("Hibernate")), any(), any()))
                .thenReturn(List.of(new TechStack(5L, "hibernate")));

        // when
        ArticleDraftAnalyzeResponse response = service.analyze(10L, member);

        // then
        assertThat(response.techstacks()).isEqualTo("hibernate");
    }

    @Test
    @DisplayName("분석할 때 크롤링한 제목(제목)과 본문(본문)을 함께 요약기에 넘긴다.")
    void analyze_passesCrawledTitleAndContent() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "name", 0);
        ArticleDraft draft = new ArticleDraft(member, "https://blog.test/1", "제목", "본문");
        when(articleDraftRepository.findById(10L)).thenReturn(Optional.of(draft));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(AiSummarization.nothing());

        // when
        service.analyze(10L, member);

        // then
        verify(aiSummarizer).summarize(eq("제목"), eq("본문"), eq(member));
    }

    @Test
    @DisplayName("분석 중 새 기술 스택 등록 이력을 남길 수 있도록 초안 id(10)와 URL을 함께 넘긴다.")
    void analyze_passesDraftIdAndUrlToResolver() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "name", 0);
        ArticleDraft draft = new ArticleDraft(member, "https://blog.test/1", "제목", "본문");
        ReflectionTestUtils.setField(draft, "id", 10L);
        when(articleDraftRepository.findById(10L)).thenReturn(Optional.of(draft));
        when(aiSummarizer.summarize(any(), any(), any())).thenReturn(new AiSummarization(
                "요약", Sector.BE, List.of(Topic.DATABASE), List.of("Hibernate")));

        // when
        service.analyze(10L, member);

        // then
        verify(techStackResolver).resolveOrRegister(List.of("Hibernate"), 10L, "https://blog.test/1");
    }
}
