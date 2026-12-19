package moaon.backend.article;

import lombok.RequiredArgsConstructor;
import moaon.backend.article.domain.ArticleCursor;
import moaon.backend.article.domain.ArticleSortType;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.dto.ArticleQueryCondition;
import moaon.backend.article.dto.ArticleSearchRequest;
import moaon.backend.global.domain.SearchKeyword;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.techStack.TechStackResolver;
import moaon.backend.techStack.domain.TechStack;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ArticleDtoConverter {

    private final TechStackResolver techStackResolver;

    public ArticleQueryCondition convert(ArticleSearchRequest r) {
        return new ArticleQueryCondition(
                r.hasSearch() ? new SearchKeyword(r.getSearch()) : null,
                r.hasSector() ? Sector.of(r.getSector()) : null,
                r.hasTopics() ? r.getTopics().stream().map(Topic::of).toList() : null,
                r.hasTechStacks() ? getTechStacks(r.getTechStacks()) : null,
                r.hasSort() ? ArticleSortType.from(r.getSort()) : ArticleSortType.CREATED_AT,
                r.getLimit(),
                r.hasCursor() ? new ArticleCursor(r.getCursor()) : null
        );
    }

    private List<TechStack> getTechStacks(List<String> names) {
        List<TechStack> techStacks = techStackResolver.resolve(names);
        if (techStacks.size() != names.size()) {
            throw new CustomException(ErrorCode.TECHSTACK_NOT_FOUND);
        }
        return techStacks;
    }
}
