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
    private static final int FAILURE_ALERT_THRESHOLD = 3;

    private final IndexTargetReader indexTargetReader;
    private final ElasticIndexingClient indexingClient;
    private final IndexEventRepository indexEventRepository;
    private final TransactionTemplate transactionTemplate;

    // 단일 스레드 스케줄러의 fixedDelay 작업에서만 접근한다.
    private int consecutiveFailures;

    /**
     * 주기 전체가 예외로 끝나면(읽기·변환 예외, bulk 요청 실패, DB 장애) 동기화가 통째로 멈춘다.
     * 일시적 오류를 거르려고 연속 실패가 임계값에 닿을 때 한 번만 ERROR로 남기고, 성공하면 초기화한다.
     */
    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
    public void syncPendingEvents() {
        if (!indexingClient.isHealthy()) {
            return;
        }

        try {
            syncOnce();
        } catch (Exception e) {
            recordFailure(e);
            return;
        }
        recordSuccess();
    }

    private void syncOnce() throws IOException {
        List<IndexTarget> targets = indexTargetReader.readPending(BATCH_SIZE);
        if (targets.isEmpty()) {
            return;
        }

        List<IndexTarget> synced = indexingClient.sync(targets);
        transactionTemplate.executeWithoutResult(status -> synced.forEach(target ->
                indexEventRepository.markAsProcessed(target.entityId(), target.revision())));

        log.info("색인 반영: 성공 {}건, 실패 {}건", synced.size(), targets.size() - synced.size());
    }

    private void recordFailure(Exception e) {
        consecutiveFailures++;
        if (consecutiveFailures < FAILURE_ALERT_THRESHOLD) {
            log.warn("색인 동기화 실패 ({}회 연속). {}", consecutiveFailures, e.toString());
            return;
        }
        if (consecutiveFailures == FAILURE_ALERT_THRESHOLD) {
            log.error("색인 동기화 중단. {}회 연속 실패", consecutiveFailures, e);
        }
    }

    private void recordSuccess() {
        if (consecutiveFailures >= FAILURE_ALERT_THRESHOLD) {
            log.info("색인 동기화 복구. {}회 연속 실패 후 성공", consecutiveFailures);
        }
        consecutiveFailures = 0;
    }
}
