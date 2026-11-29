package moaon.backend.search.indexing.batch;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.tasks.GetTasksResponse;
import moaon.backend.search.ElasticsearchClientConfig;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.index.AliasAction;
import org.springframework.data.elasticsearch.core.index.AliasAction.Add;
import org.springframework.data.elasticsearch.core.index.AliasAction.Remove;
import org.springframework.data.elasticsearch.core.index.AliasAction.RemoveIndex;
import org.springframework.data.elasticsearch.core.index.AliasActionParameters;
import org.springframework.data.elasticsearch.core.index.AliasActions;
import org.springframework.data.elasticsearch.core.index.Settings;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.query.BulkOptions;
import org.springframework.data.elasticsearch.core.query.IndexQuery;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@Component
class ElasticBatchClient {

    private static final BulkOptions BULK_OPTIONS_TIMEOUT = BulkOptions.builder()
            .withTimeout(Duration.ofSeconds(90))
            .build();
    private static final Duration TASK_POLL_INTERVAL = Duration.ofSeconds(10);
    private static final Duration TASK_MAX_WAIT = Duration.ofHours(1);

    private final ElasticsearchOperations ops;
    private final ElasticsearchClient esClient;

    public ElasticBatchClient(
            @Qualifier(ElasticsearchClientConfig.BULK_OPERATIONS) ElasticsearchOperations ops,
            @Qualifier(ElasticsearchClientConfig.BULK_CLIENT) ElasticsearchClient esClient
    ) {
        this.ops = ops;
        this.esClient = esClient;
    }

    public boolean createIndex(IndexCoordinates indexWrapper, Class<?> documentClass) {
        IndexOperations iops = ops.indexOps(indexWrapper);
        if (iops.exists()) {
            throw new IllegalStateException("index already exists : " + indexWrapper.getIndexName());
        }

        Document mapping = iops.createMapping(documentClass);
        Settings settings = iops.createSettings(documentClass);

        return iops.create(settings, mapping);
    }

    public void updateRefreshInterval(IndexCoordinates indexWrapper, String refreshInterval) {
        try {
            esClient.indices().putSettings(r -> r
                    .index(indexWrapper.getIndexName())
                    .settings(s -> s.refreshInterval(t -> t.time(refreshInterval)))
            );
        } catch (IOException e) {
            throw new IllegalStateException("index settings 업데이트 실패: " + indexWrapper.getIndexName(), e);
        }
    }

    // forcemerge 소요 시간은 데이터 크기에 비례해 소켓 timeout을 넘길 수 있으므로 task로 제출하고 완료를 폴링한다.
    public void forcemerge(IndexCoordinates indexWrapper) {
        String indexName = indexWrapper.getIndexName();
        try {
            String taskId = esClient.indices().forcemerge(f -> f
                    .index(indexName)
                    .maxNumSegments(1L)
                    .waitForCompletion(false)
            ).task();
            waitForTask(taskId, indexName);
        } catch (IOException e) {
            throw new IllegalStateException("forcemerge 실패: " + indexName, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("forcemerge 대기 중 인터럽트: " + indexName, e);
        }
    }

    private void waitForTask(String taskId, String indexName) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + TASK_MAX_WAIT.toNanos();
        while (System.nanoTime() < deadline) {
            GetTasksResponse response = esClient.tasks().get(g -> g.taskId(taskId));
            if (response.completed()) {
                if (response.error() != null) {
                    throw new IllegalStateException(
                            "forcemerge 실패: " + indexName + " (" + response.error().reason() + ")");
                }
                return;
            }
            Thread.sleep(TASK_POLL_INTERVAL.toMillis());
        }
        throw new IllegalStateException("forcemerge 대기 시간 초과: " + indexName + " (task: " + taskId + ")");
    }

    public void bulkIndex(List<IndexQuery> documentQueries, IndexCoordinates indexWrapper) {
        ops.bulkIndex(documentQueries, BULK_OPTIONS_TIMEOUT, indexWrapper);
    }

    public void switchAlias(
            IndexCoordinates newIndexWrapper,
            Set<String> oldIndexNames,
            IndexCoordinates aliasWrapper
    ) {
        IndexOperations iops = ops.indexOps(newIndexWrapper);
        AliasActions aliasActions = new AliasActions();

        aliasActions.add(addNewIndex(aliasWrapper, iops));
        if (!CollectionUtils.isEmpty(oldIndexNames)) {
            aliasActions.add(removeOldIndices(oldIndexNames, aliasWrapper));
        }

        iops.alias(aliasActions);
    }

    private AliasAction addNewIndex(IndexCoordinates aliasWrapper, IndexOperations iops) {
        return new Add(AliasActionParameters.builder()
                .withIndices(iops.getIndexCoordinates().getIndexNames())
                .withAliases(aliasWrapper.getIndexName())
                .withIsWriteIndex(true)
                .build());
    }

    private Remove removeOldIndices(Set<String> oldIndexNames, IndexCoordinates aliasWrapper) {
        return new Remove(AliasActionParameters.builder()
                .withIndices(oldIndexNames.toArray(String[]::new))
                .withAliases(aliasWrapper.getIndexName())
                .build());
    }

    public void removeAlias(IndexCoordinates indexWrapper, IndexCoordinates aliasWrapper) {
        IndexOperations iops = ops.indexOps(indexWrapper);
        AliasActions aliasActions = new AliasActions();
        AliasAction action = new RemoveIndex(AliasActionParameters.builder()
                .withIndices(iops.getIndexCoordinates().getIndexNames())
                .withAliases(aliasWrapper.getIndexName())
                .build());
        aliasActions.add(action);

        iops.alias(aliasActions);
    }

    public Set<String> findIndexNamesByAlias(IndexCoordinates aliasWrapper) {
        IndexOperations iops = ops.indexOps(aliasWrapper);
        if (!iops.exists()) {
            return Collections.emptySet();
        }

        return iops.getAliasesForIndex(aliasWrapper.getIndexName()).keySet();
    }

    public Set<String> findIndexNamesByPattern(String pattern) {
        try {
            return esClient.indices().get(g -> g.index(pattern)).result().keySet();
        } catch (IOException e) {
            throw new IllegalStateException("인덱스 조회 실패: " + pattern, e);
        }
    }

    public void deleteIndex(IndexCoordinates indexWrapper) {
        IndexOperations iops = ops.indexOps(indexWrapper);
        iops.delete();
    }
}
