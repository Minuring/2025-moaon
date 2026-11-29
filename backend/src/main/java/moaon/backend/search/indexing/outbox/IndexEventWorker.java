package moaon.backend.search.indexing.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import moaon.backend.search.indexing.IndexTarget;
import moaon.backend.search.indexing.IndexTargetReader;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class IndexEventWorker {

    private static final int BATCH_SIZE = 1000;

    private final IndexTargetReader indexTargetReader;
    private final ElasticIndexingClient indexingClient;
    private final IndexEventRepository indexEventRepository;
    private final TransactionTemplate transactionTemplate;

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
    public void syncPendingEvents() throws IOException {
        if (!indexingClient.isHealthy()) {
            return;
        }

        List<IndexTarget> targets = indexTargetReader.readPending(BATCH_SIZE);
        if (targets.isEmpty()) {
            return;
        }

        List<IndexTarget> synced = indexingClient.sync(targets);
        transactionTemplate.executeWithoutResult(status -> synced.forEach(target ->
                indexEventRepository.markAsProcessed(target.entityId(), target.revision())));

        log.info("색인 반영: 성공 {}건, 실패 {}건", synced.size(), targets.size() - synced.size());
    }
}
