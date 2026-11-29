package moaon.backend.search.indexing;

import moaon.backend.search.query.ArticleDocument;
import org.springframework.lang.Nullable;

public record IndexTarget(
        long entityId,
        long revision,
        @Nullable ArticleDocument document
) {

    public boolean isDelete() {
        return document == null;
    }
}
