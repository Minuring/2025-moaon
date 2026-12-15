package moaon.backend.article.draft.service;

import java.net.URL;
import java.util.List;
import moaon.backend.article.draft.client.FinderCrawlResult;
import moaon.backend.article.draft.client.AiSummarization;
import moaon.backend.article.draft.client.AiSummarizer;
import moaon.backend.article.draft.client.ContentFinder;
import moaon.backend.article.draft.client.ContentFinders;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.article.draft.ArticleDraftRepository;
import moaon.backend.article.draft.dto.ArticleDraftAnalyzeResponse;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.global.util.Parsers;
import moaon.backend.member.Member;
import moaon.backend.member.service.MemberService;
import moaon.backend.techStack.domain.TechStack;
import moaon.backend.techStack.TechStackResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Transactional(readOnly = true)
public class ArticleDraftService {

    private final ArticleDraftRepository articleDraftRepository;
    private final ContentFinders contentFinders;
    private final AiSummarizer aiSummarizer;
    private final TechStackResolver techStackResolver;
    private final MemberService memberService;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;

    public ArticleDraftService(
            ArticleDraftRepository articleDraftRepository,
            ContentFinders contentFinders,
            AiSummarizer aiSummarizer,
            TechStackResolver techStackResolver,
            MemberService memberService,
            PlatformTransactionManager transactionManager
    ) {
        this.articleDraftRepository = articleDraftRepository;
        this.contentFinders = contentFinders;
        this.aiSummarizer = aiSummarizer;
        this.techStackResolver = techStackResolver;
        this.memberService = memberService;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ArticleDraft create(String url, Member member) {
        URL parsedUrl = Parsers.parseURL(url);
        ContentFinder finder = contentFinders.getFinder(parsedUrl);
        FinderCrawlResult crawlResult = finder.crawl(parsedUrl);

        ArticleDraft draft = new ArticleDraft(member, url, crawlResult.title(), crawlResult.content());
        return articleDraftRepository.save(draft);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ArticleDraftAnalyzeResponse analyze(Long draftId, Member member) {
        ArticleDraft draft = readTransaction.execute(status -> getOwnedDraft(draftId, member));

        AiSummarization summarization = aiSummarizer.summarize(draft.getCrawledTitle(), draft.getCrawledContent(), member);
        if (summarization.isBlank()) {
            return readTransaction.execute(status ->
                    ArticleDraftAnalyzeResponse.from(getOwnedDraft(draftId, member)));
        }
        List<TechStack> resolvedTechStacks = techStackResolver.resolveOrRegister(
                summarization.techStacks(), draft.getId(), draft.getUrl());
        return writeTransaction.execute(status -> ArticleDraftAnalyzeResponse.from(
                applyAnalysis(draftId, member, summarization, resolvedTechStacks)));
    }

    private ArticleDraft applyAnalysis(
            Long draftId,
            Member member,
            AiSummarization summarization,
            List<TechStack> resolvedTechStacks
    ) {
        ArticleDraft draft = getOwnedDraft(draftId, member);
        memberService.increaseCrawlCount(member.getId());
        draft.applyAnalysis(
                summarization.summary(),
                summarization.sector(),
                summarization.topics(),
                resolvedTechStacks.stream().map(TechStack::getName).toList()
        );
        return draft;
    }

    private ArticleDraft getOwnedDraft(Long draftId, Member member) {
        ArticleDraft draft = articleDraftRepository.findById(draftId)
                .orElseThrow(() -> new CustomException(ErrorCode.ARTICLE_DRAFT_NOT_FOUND));
        if (!draft.isOwnedBy(member)) {
            throw new CustomException(ErrorCode.UNAUTHORIZED_MEMBER);
        }
        return draft;
    }
}
