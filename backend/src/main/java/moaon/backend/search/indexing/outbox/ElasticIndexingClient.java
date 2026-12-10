package moaon.backend.search.indexing.outbox;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.HealthStatus;
import co.elastic.clients.elasticsearch._types.VersionType;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import moaon.backend.search.ElasticsearchClientConfig;
import moaon.backend.search.indexing.IndexTarget;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * ElasticsearchClient를 직접 의존하면 테스트에서 client._transport().jsonpMapper() 같은
 * 내부 체이닝까지 스텁해야 해서 목킹이 번거롭다. IndexEventWorker가 이 얇은 래퍼에만
 * 의존하게 해서, 테스트에서는 이 클래스 하나만 목킹하면 되게 한다.
 */
@Slf4j
@Component
class ElasticIndexingClient {

    private static final String INDEX_NAME = "articles";
    private static final int HEALTH_CHECK_INTERVAL_SECONDS = 5;
    private static final int VERSION_CONFLICT = 409;
    private static final int TOO_MANY_REQUESTS = 429;

    private final ElasticsearchClient bulkClient;
    private final ElasticsearchClient healthCheckClient;
    private final Map<Long, Long> reportedFailures = new HashMap<>(); // 중복 로깅 방지
    @Getter
    private volatile boolean healthy = true;

    ElasticIndexingClient(
            @Qualifier(ElasticsearchClientConfig.BULK_CLIENT) ElasticsearchClient bulkClient,
            ElasticsearchClient healthCheckClient
    ) {
        this.bulkClient = bulkClient;
        this.healthCheckClient = healthCheckClient;
    }

    public List<IndexTarget> sync(List<IndexTarget> targets) throws IOException {
        List<BulkOperation> operations = targets.stream()
                .map(this::toOperation)
                .toList();
        BulkResponse response = bulkClient.bulk(b -> b.operations(operations));

        List<IndexTarget> synced = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) {
            IndexTarget target = targets.get(i);
            BulkResponseItem item = response.items().get(i);
            if (item.error() == null || item.status() == VERSION_CONFLICT) {
                synced.add(target);
                if (!reportedFailures.isEmpty()) {
                    reportedFailures.remove(target.entityId());
                }
            } else if (isPermanentFailure(item.status())) {
                logPermanentFailure(target, item);
            } else {
                log.warn("색인 실패(재시도). entityId={}, status={}, reason={}",
                        targets.get(i).entityId(), item.status(), item.error().reason());
            }
        }
        return synced;
    }

    /**
     * 처음 한 번 / 새 revision에서 다시 실패 / 애플리케이션 재시작 시 로깅
     */
    private void logPermanentFailure(IndexTarget target, BulkResponseItem item) {
        Long previousRevision = reportedFailures.put(target.entityId(), target.revision());
        if (previousRevision == null || previousRevision != target.revision()) {
            log.error("색인 영구 실패. entityId={}, revision={}, status={}, reason={}",
                    target.entityId(), target.revision(), item.status(), item.error().reason());
        }
    }

    /**
     * 4xx는 문서·요청 자체의 문제라 재시도해도 같은 결과가 나온다. 단 429(큐 포화, 디스크 flood-stage 차단)는 클러스터가 회복되면 풀리는 일시적 실패라 제외한다.
     */
    private boolean isPermanentFailure(int status) {
        return status >= 400 && status < 500 && status != TOO_MANY_REQUESTS;
    }

    private BulkOperation toOperation(IndexTarget target) {
        String id = String.valueOf(target.entityId());
        if (target.isDelete()) {
            return BulkOperation.of(op -> op.delete(d -> d
                    .index(INDEX_NAME)
                    .id(id)
                    .version(target.revision())
                    .versionType(VersionType.ExternalGte)));
        }
        return BulkOperation.of(op -> op.index(i -> i
                .index(INDEX_NAME)
                .id(id)
                .document(target.document().convertToJson())
                .version(target.revision())
                .versionType(VersionType.ExternalGte)));
    }

    @Scheduled(fixedDelay = HEALTH_CHECK_INTERVAL_SECONDS, timeUnit = TimeUnit.SECONDS)
    public void refreshHealthStatus() {
        boolean prev = healthy;
        String reason;
        try {
            HealthStatus status = healthCheckClient.cluster().health().status();
            healthy = HealthStatus.Red != status;
            reason = "status=" + status;
        } catch (IOException e) {
            healthy = false;
            reason = e.getMessage();
        }
        if (prev && !healthy) {
            log.error("Elasticsearch unhealthy로 변경되어 색인 반영 중단. {}", reason);
        } else if (!prev && healthy) {
            log.info("Elasticsearch healthy로 복구되어 색인 반영 재개. {}", reason);
        }
    }
}
