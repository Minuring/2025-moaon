package moaon.backend.search.indexing.outbox;

import moaon.backend.article.domain.Article;
import moaon.backend.article.repository.ArticleRepository;
import moaon.backend.fixture.DatabaseCleanupExtension;
import moaon.backend.fixture.RepositoryHelper;
import moaon.backend.search.indexing.IndexTarget;
import moaon.backend.search.indexing.outbox.IndexEvent.Action;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@Import(RepositoryHelper.class)
@ExtendWith(DatabaseCleanupExtension.class)
@SpringBootTest
class IndexEventWorkerStaleOverwriteTest {

    @Autowired
    private IndexEventRepository indexEventRepository;

    @Autowired
    private ArticleRepository articleRepository;

    @Autowired
    private RepositoryHelper repositoryHelper;

    @Autowired
    private IndexEventWorker indexEventWorker;

    @MockitoBean
    private ElasticIndexingClient indexingClient;

    @Test
    @DisplayName("두 스케줄러가 같은 글을 동시에 처리해도 늦게 쓴 과거 상태가 ES의 최신 문서를 덮어쓰지 않는다")
    void staleWriteDoesNotOverwriteLatestDocument() throws Exception {
        // given
        Map<Long, IndexTarget> esStore = new ConcurrentHashMap<>();
        AtomicInteger syncCalls = new AtomicInteger();
        CountDownLatch staleReadDone = new CountDownLatch(1);
        CountDownLatch latestWriteDone = new CountDownLatch(1);

        when(indexingClient.isHealthy()).thenReturn(true);
        when(indexingClient.sync(anyList())).thenAnswer(invocation -> {
            List<IndexTarget> targets = invocation.getArgument(0);
            if (syncCalls.getAndIncrement() == 0) {
                staleReadDone.countDown();
                latestWriteDone.await(5, TimeUnit.SECONDS);
            }
            targets.forEach(target -> esStore.merge(target.entityId(), target,
                    (stored, incoming) -> incoming.revision() >= stored.revision() ? incoming : stored));
            return targets;
        });

        Article article = repositoryHelper.saveAnyArticle();
        Long articleId = article.getId();
        indexEventRepository.merge(new IndexEvent(articleId, Action.INDEXING));

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            // when
            Future<?> staleScheduler = executor.submit(() -> {
                indexEventWorker.syncPendingEvents();
                return null;
            });
            assertThat(staleReadDone.await(5, TimeUnit.SECONDS)).isTrue();

            articleRepository.increaseClickCount(articleId);
            indexEventRepository.merge(new IndexEvent(articleId, Action.INDEXING));

            indexEventWorker.syncPendingEvents();
            latestWriteDone.countDown();

            staleScheduler.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        // then
        IndexTarget stored = esStore.get(articleId);
        assertThat(stored.revision()).isEqualTo(2);
        assertThat(stored.document().getClicks()).isEqualTo(1);
        assertThat(indexEventRepository.findByEntityId(articleId).orElseThrow().isProcessed()).isTrue();
    }
}
