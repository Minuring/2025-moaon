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
import java.util.List;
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

    private final ElasticsearchClient bulkClient;
    private final ElasticsearchClient healthCheckClient;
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
            BulkResponseItem item = response.items().get(i);
            if (item.error() == null || item.status() == VERSION_CONFLICT) {
                synced.add(targets.get(i));
            } else {
                log.warn("색인 실패. entityId={}, status={}, reason={}",
                        targets.get(i).entityId(), item.status(), item.error().reason());
            }
        }
        return synced;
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
        try {
            healthy = HealthStatus.Red != healthCheckClient.cluster().health().status();
        } catch (IOException ignore) {
            healthy = false;
        }
        if (prev != healthy) {
            log.info("Elasticsearch healthy : {}로 변경됨", healthy);
        }
    }
}
