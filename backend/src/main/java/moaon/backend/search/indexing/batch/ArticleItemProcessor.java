package moaon.backend.search.indexing.batch;

import moaon.backend.search.indexing.IndexTarget;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.data.elasticsearch.core.query.IndexQuery;
import org.springframework.data.elasticsearch.core.query.IndexQueryBuilder;

public class ArticleItemProcessor implements ItemProcessor<IndexTarget, IndexQuery> {

    @Override
    public IndexQuery process(IndexTarget target) {
        if (target.isDelete()) {
            return null;
        }
        return new IndexQueryBuilder()
                .withObject(target.document())
                .withVersion(target.revision())
                .build();
    }
}
