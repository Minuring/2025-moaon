package moaon.backend.article.draft.dto;

import java.util.List;
import java.util.stream.Collectors;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.ArticleDraft;

public record ArticleDraftAnalyzeResponse(
        String summary,
        String sector,
        String topics,
        String techstacks,
        String techstackCandidates,
        int remainingCount
) {

    public static ArticleDraftAnalyzeResponse of(ArticleDraft draft, List<String> techStackCandidates) {
        String summary = draft.getAnalyzedSummary() == null ? "" : draft.getAnalyzedSummary();
        String sector = draft.getAnalyzedSector() == null ? "" : draft.getAnalyzedSector().getName();
        String topics = draft.getAnalyzedTopics().stream()
                .map(Topic::getName)
                .collect(Collectors.joining(","));
        String techstacks = String.join(",", draft.getAnalyzedTechStacks());
        String techstackCandidates = String.join(",", techStackCandidates);
        return new ArticleDraftAnalyzeResponse(
                summary, sector, topics, techstacks, techstackCandidates, draft.getMember().getTodayRemainingTokens());
    }

    // 초안에는 새 후보(techstackCandidates)가 저장되지 않는다.
    public static ArticleDraftAnalyzeResponse withoutCandidates(ArticleDraft draft) {
        return of(draft, List.of());
    }
}
