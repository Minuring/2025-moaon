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
        int remainingCount
) {

    public static ArticleDraftAnalyzeResponse of(ArticleDraft draft, List<String> techStackNames) {
        String summary = draft.getAnalyzedSummary() == null ? "" : draft.getAnalyzedSummary();
        String sector = draft.getAnalyzedSector() == null ? "" : draft.getAnalyzedSector().getName();
        String topics = draft.getAnalyzedTopics().stream()
                .map(Topic::getName)
                .collect(Collectors.joining(","));
        String techstacks = String.join(",", techStackNames);
        return new ArticleDraftAnalyzeResponse(
                summary, sector, topics, techstacks, draft.getMember().getTodayRemainingTokens());
    }
}
