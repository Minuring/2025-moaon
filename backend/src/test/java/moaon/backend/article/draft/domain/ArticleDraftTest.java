package moaon.backend.article.draft.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import moaon.backend.article.domain.Sector;
import moaon.backend.article.domain.Topic;
import moaon.backend.article.draft.ArticleDraft;
import moaon.backend.fixture.Fixtures;
import moaon.backend.member.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ArticleDraftTest {

    @DisplayName("applyAnalysis: 255자 이하 요약은 그대로 저장한다")
    @Test
    void applyAnalysis_keepsShortSummary() {
        ArticleDraft draft = new ArticleDraft(Fixtures.anyMember(), "https://example.com", "title", "content");

        draft.applyAnalysis("짧은 요약입니다.", Sector.BE, List.of(Topic.TECHNOLOGY_ADOPTION), List.of());

        assertThat(draft.getAnalyzedSummary()).isEqualTo("짧은 요약입니다.");
    }

    @DisplayName("applyAnalysis: 255자를 초과하는 요약은 컬럼 길이에 맞게 잘라서 저장한다")
    @Test
    void applyAnalysis_truncatesLongSummary() {
        ArticleDraft draft = new ArticleDraft(Fixtures.anyMember(), "https://example.com", "title", "content");
        String longSummary = "가".repeat(300);

        draft.applyAnalysis(longSummary, Sector.BE, List.of(Topic.TECHNOLOGY_ADOPTION), List.of());

        assertThat(draft.getAnalyzedSummary().length()).isLessThanOrEqualTo(255);
    }

    @DisplayName("applyAnalysis: 오늘 3번 분석한 작성자의 분석 횟수는 4가 된다")
    @Test
    void applyAnalysis_increasesCrawlCount() {
        // given
        Member member = new Member(1L, "socialId", "abc@gmail.com", "name", 3);
        ArticleDraft draft = new ArticleDraft(member, "https://example.com", "title", "content");

        // when
        draft.applyAnalysis("요약", Sector.BE, List.of(Topic.TECHNOLOGY_ADOPTION), List.of());

        // then
        assertThat(member.getCrawlCount()).isEqualTo(4);
    }
}
