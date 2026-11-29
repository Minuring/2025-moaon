package moaon.backend.search.indexing.outbox;

import moaon.backend.article.domain.Article;
import moaon.backend.fixture.DatabaseCleanupExtension;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.search.indexing.IndexTarget;
import moaon.backend.search.indexing.outbox.IndexEvent.Action;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Import(RepositoryHelper.class)
@ExtendWith(DatabaseCleanupExtension.class)
@SpringBootTest
class IndexEventWorkerTest {

    @Autowired
    private IndexEventRepository indexEventRepository;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @Autowired
    private IndexEventWorker indexEventWorker;

    @MockitoBean
    private ElasticIndexingClient indexingClient;

    @Test
    @DisplayName("ES가 비정상이면 대상이 있어도 건너뛴다")
    void skipsWhenClusterUnhealthy() throws IOException {
        // given
        when(indexingClient.isHealthy()).thenReturn(false);
        Article article = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(article.getId(), Action.INDEXING));

        // when
        indexEventWorker.syncPendingEvents();

        // then
        verify(indexingClient, never()).sync(anyList());
        assertThat(isProcessed(article.getId())).isFalse();
    }

    @Test
    @DisplayName("처리 대상이 없으면 ES를 호출하지 않는다")
    void doesNothingWhenNoEvents() throws IOException {
        // given
        when(indexingClient.isHealthy()).thenReturn(true);

        // when
        indexEventWorker.syncPendingEvents();

        // then
        verify(indexingClient, never()).sync(anyList());
    }

    @Test
    @DisplayName("현재 revision을 버전으로 ES에 보내고, 반영되면 처리 완료로 남긴다")
    void syncsWithCurrentRevision() throws IOException {
        // given
        syncSucceeds();
        Article article = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(article.getId(), Action.INDEXING));
        indexEventRepository.merge(new IndexEvent(article.getId(), Action.INDEXING));

        // when
        indexEventWorker.syncPendingEvents();

        // then
        IndexTarget target = capturedSingleTarget();
        assertThat(target.revision()).isEqualTo(2);
        assertThat(target.document().getId()).isEqualTo(article.getId());
        assertThat(isProcessed(article.getId())).isTrue();
    }

    @Test
    @DisplayName("DELETED 이벤트는 삭제 대상으로 보낸다")
    void sendsDeleteForDeletedEvent() throws IOException {
        // given
        syncSucceeds();
        Article article = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(article.getId(), Action.DELETED));

        // when
        indexEventWorker.syncPendingEvents();

        // then
        assertThat(capturedSingleTarget().isDelete()).isTrue();
        assertThat(isProcessed(article.getId())).isTrue();
    }

    @Test
    @DisplayName("반영되지 않은 대상은 처리 완료로 남기지 않아 다음 회차에 다시 처리된다")
    void keepsUnsyncedTargetsPending() throws IOException {
        // given
        when(indexingClient.isHealthy()).thenReturn(true);
        when(indexingClient.sync(anyList())).thenReturn(List.of());
        Article article = repositoryHelper.saveAnyArticle();
        indexEventRepository.merge(new IndexEvent(article.getId(), Action.INDEXING));

        // when
        indexEventWorker.syncPendingEvents();

        // then
        assertThat(isProcessed(article.getId())).isFalse();
    }

    private void syncSucceeds() throws IOException {
        when(indexingClient.isHealthy()).thenReturn(true);
        when(indexingClient.sync(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @SuppressWarnings("unchecked")
    private IndexTarget capturedSingleTarget() throws IOException {
        ArgumentCaptor<List<IndexTarget>> captor = ArgumentCaptor.forClass(List.class);
        verify(indexingClient).sync(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        return captor.getValue().getFirst();
    }

    private boolean isProcessed(Long articleId) {
        return indexEventRepository.findByEntityId(articleId).orElseThrow().isProcessed();
    }
}
