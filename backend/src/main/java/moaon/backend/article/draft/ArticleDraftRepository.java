package moaon.backend.article.draft;

import moaon.backend.article.draft.analysis.AiSummarization;
import moaon.backend.global.exception.custom.CustomException;
import moaon.backend.global.exception.custom.ErrorCode;
import moaon.backend.techStack.domain.TechStack;
import org.hibernate.Hibernate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface ArticleDraftRepository extends JpaRepository<ArticleDraft, Long> {

    default ArticleDraft getById(Long id) {
        return findById(id).orElseThrow(() -> new CustomException(ErrorCode.ARTICLE_DRAFT_NOT_FOUND));
    }

    /*
    작성자와 분석 결과까지 읽어 두어 트랜잭션이 끝난 뒤에도 쓸 수 있다.
     */
    @Transactional(readOnly = true)
    default ArticleDraft getWithAnalysis(Long id) {
        ArticleDraft draft = getById(id);
        Hibernate.initialize(draft.getMember());
        Hibernate.initialize(draft.getAnalyzedTopics());
        Hibernate.initialize(draft.getAnalyzedTechStacks());
        return draft;
    }

    @Transactional
    default ArticleDraft saveAnalysis(Long id, AiSummarization summarization, List<TechStack> techStacks) {
        ArticleDraft draft = getWithAnalysis(id);
        draft.applyAnalysis(
                summarization.summary(),
                summarization.sector(),
                summarization.topics(),
                techStacks.stream().map(TechStack::getName).toList()
        );
        return draft;
    }

    @Modifying
    @Query("delete from ArticleDraft d where d.createdAt < :threshold")
    int deleteByCreatedAtBefore(@Param("threshold") LocalDateTime threshold);
}
