package moaon.backend.search.indexing;

import moaon.backend.article.domain.Article;
import moaon.backend.fixture.DatabaseCleanupExtension;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.search.indexing.outbox.IndexEvent;
import moaon.backend.search.indexing.outbox.IndexEvent.Action;
import moaon.backend.search.indexing.outbox.IndexEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@Import(RepositoryHelper.class)
@ExtendWith(DatabaseCleanupExtension.class)
@SpringBootTest
class IndexTargetReaderTest {

    @Autowired
    private IndexTargetReader indexTargetReader;

    @Autowired
    private IndexEventRepository indexEventRepository;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @Test
    @DisplayName("readPending: 반영이 필요한 이벤트만 현재 revision과 함께 읽는다")
    void readPendingReadsOnlyUnprocessed() {
        // given
        Article pending = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(pending.getId(), Action.INDEXING));
        indexEventRepository.merge(new IndexEvent(pending.getId(), Action.INDEXING));

        Article processed = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(processed.getId(), Action.INDEXING));
        indexEventRepository.markAsProcessed(processed.getId(), 1);

        // when
        List<IndexTarget> targets = indexTargetReader.readPending(10);

        // then
        assertThat(targets).singleElement().satisfies(target -> {
            assertThat(target.entityId()).isEqualTo(pending.getId());
            assertThat(target.revision()).isEqualTo(2);
            assertThat(target.document().getId()).isEqualTo(pending.getId());
        });
    }

    @Test
    @DisplayName("readPending: limit만큼만 읽는다")
    void readPendingRespectsLimit() {
        // given
        for (int i = 0; i < 3; i++) {
            Article article = repositoryHelper.saveAnyArticle();
            indexEventRepository.merge(new IndexEvent(article.getId(), Action.INDEXING));
        }

        // when
        List<IndexTarget> targets = indexTargetReader.readPending(2);

        // then
        assertThat(targets).hasSize(2);
    }

    @Test
    @DisplayName("readPending: 글이 없거나 DELETED 이벤트면 삭제 대상이다")
    void readPendingMarksDeleteTargets() {
        // given
        long missingArticleId = 999_999L;
        indexEventRepository.merge(new IndexEvent(missingArticleId, Action.INDEXING));

        Article deleteRequested = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(deleteRequested.getId(), Action.DELETED));

        // when
        List<IndexTarget> targets = indexTargetReader.readPending(10);

        // then
        assertThat(targets).hasSize(2).allMatch(IndexTarget::isDelete);
    }

    @Test
    @DisplayName("readArticlesAfter: 글을 id 순으로 읽고, 이벤트가 없던 글은 revision 0이다")
    void readArticlesAfterUsesEventRevision() {
        // given
        Article withoutEvent = repositoryHelper.saveAnyArticle();
        Article withEvent = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(withEvent.getId(), Action.INDEXING));
        indexEventRepository.merge(new IndexEvent(withEvent.getId(), Action.INDEXING));

        // when
        List<IndexTarget> targets = indexTargetReader.readArticlesAfter(0L, 10);

        // then
        assertThat(targets).extracting(IndexTarget::entityId, IndexTarget::revision)
                .containsExactly(
                        tuple(withoutEvent.getId(), 0L),
                        tuple(withEvent.getId(), 2L)
                );
    }
}
