package moaon.backend.article.dto;

import moaon.backend.article.domain.Article;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.project.domain.Project;
import moaon.backend.techStack.domain.TechStack;

import java.time.LocalDateTime;
import java.util.List;

public record ArticleCreateParams(
        Long projectId,
        String title,
        String summary,
        List<String> techStackNames,
        Long draftId,
        Sector sector,
        List<Topic> topics
) {

    public static ArticleCreateParams from(ArticleCreateRequest request) {
        return new ArticleCreateParams(
                request.projectId(),
                request.title(),
                request.summary(),
                request.techStacks(),
                request.draftId(),
                Sector.of(request.sector()),
                request.topics().stream().map(Topic::of).toList()
        );
    }

    public Article createArticle(Project project, ArticleDraft draft, List<TechStack> techStacks) {
        return new Article(
                title,
                summary,
                draft.getUrl(),
                LocalDateTime.now(),
                project,
                sector,
                topics,
                techStacks
        );
    }
}
