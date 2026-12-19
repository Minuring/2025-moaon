package moaon.backend.article.draft.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.article.draft.ArticleDraftRepository;
import moaon.backend.article.draft.analysis.AiSummarization;
import moaon.backend.article.draft.analysis.AiSummarizer;
import moaon.backend.article.draft.crawl.ContentFinders;
import moaon.backend.article.draft.crawl.FinderCrawlResult;
import moaon.backend.article.draft.dto.ArticleDraftAnalyzeResponse;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.global.util.Parsers;
import moaon.backend.member.Member;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStackClassification;
import org.springframework.stereotype.Service;

import java.net.URL;
import java.util.Optional;

/*
크롤링과 LLM 호출은 수십 초가 걸릴 수 있어, 그동안 DB 연결을 잡지 않도록 이 클래스에는 @Transactional 을 붙이지 않는다.
트랜잭션은 Repository 메서드 안에서만 연다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleDraftService {

    private final ArticleDraftRepository articleDraftRepository;
    private final ContentFinders contentFinders;
    private final AiSummarizer aiSummarizer;
    private final TechStackResolver techStackResolver;

    public ArticleDraft create(String url, Member member) {
        URL parsedUrl = Parsers.parseURL(url);
        FinderCrawlResult crawlResult = contentFinders.getFinder(parsedUrl).crawl(parsedUrl);
        return articleDraftRepository.save(
                new ArticleDraft(member, url, crawlResult.title(), crawlResult.content()));
    }

    public ArticleDraftAnalyzeResponse analyze(Long draftId, Member member) {
        ArticleDraft draft = getOwnedDraft(draftId, member);
        return summarize(draft, member)
                .map(summarization -> {
                    TechStackClassification classification = techStackResolver.classify(summarization.techStacks());
                    ArticleDraft analyzedDraft = articleDraftRepository.saveAnalysis(draft.getId(), summarization, classification.found());
                    return ArticleDraftAnalyzeResponse.of(analyzedDraft, classification.notFound());
                })
                .orElseGet(() -> ArticleDraftAnalyzeResponse.withoutCandidates(draft));
    }

    private Optional<AiSummarization> summarize(ArticleDraft draft, Member member) {
        if (member.isCrawlCountOvered()) {
            log.info("사용자 하루 토큰 횟수 한계입니다. memberId: {}", member.getId());
            return Optional.empty();
        }
        return aiSummarizer.summarize(draft.getCrawledTitle(), draft.getCrawledContent());
    }

    private ArticleDraft getOwnedDraft(Long draftId, Member member) {
        ArticleDraft draft = articleDraftRepository.getWithAnalysis(draftId);
        if (!draft.isOwnedBy(member)) {
            throw new CustomException(ErrorCode.UNAUTHORIZED_MEMBER);
        }
        return draft;
    }
}
