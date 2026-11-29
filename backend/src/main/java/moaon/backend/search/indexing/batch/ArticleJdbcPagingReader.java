package moaon.backend.search.indexing.batch;

import moaon.backend.search.indexing.IndexTarget;
import moaon.backend.search.indexing.IndexTargetReader;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.ItemReader;
import org.springframework.batch.item.ItemStream;

import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

public class ArticleJdbcPagingReader implements ItemReader<IndexTarget>, ItemStream {

    private static final String LAST_ID_KEY = "lastId";

    private final IndexTargetReader indexTargetReader;
    private final int pageSize;

    private long lastId = 0L;
    private final Queue<IndexTarget> buffer = new LinkedList<>();
    private boolean exhausted = false;

    public ArticleJdbcPagingReader(IndexTargetReader indexTargetReader, int pageSize) {
        this.indexTargetReader = indexTargetReader;
        this.pageSize = pageSize;
    }

    @Override
    public IndexTarget read() {
        if (buffer.isEmpty() && !exhausted) {
            fetchNextPage();
        }
        return buffer.poll();
    }

    private void fetchNextPage() {
        List<IndexTarget> page = indexTargetReader.readArticlesAfter(lastId, pageSize);
        if (page.isEmpty()) {
            exhausted = true;
            return;
        }
        lastId = page.getLast().entityId();
        buffer.addAll(page);
    }

    @Override
    public void open(ExecutionContext executionContext) {
        if (executionContext.containsKey(LAST_ID_KEY)) {
            lastId = executionContext.getLong(LAST_ID_KEY);
        }
    }

    @Override
    public void update(ExecutionContext executionContext) {
        executionContext.putLong(LAST_ID_KEY, lastId);
    }

    @Override
    public void close() {
        buffer.clear();
    }
}
