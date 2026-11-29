package moaon.backend.search.indexing.batch;

import moaon.backend.article.domain.Sector;
import moaon.backend.search.indexing.IndexTarget;
import moaon.backend.search.query.ArticleDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.core.query.IndexQuery;

import java.time.LocalDateTime;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

class ArticleItemProcessorTest {

    private final ArticleItemProcessor processor = new ArticleItemProcessor();

    @Test
    @DisplayName("revision을 버전으로 붙여 색인 요청을 만든다")
    void attachesRevisionAsVersion() {
        // given
        ArticleDocument document = new ArticleDocument(1L, "title", "summary", "content", Sector.BE,
                new HashSet<>(), new HashSet<>(), 0, LocalDateTime.now(), 1L, "project", "url");

        // when
        IndexQuery query = processor.process(new IndexTarget(1L, 3L, document));

        // then
        assertThat(query.getVersion()).isEqualTo(3L);
        assertThat(query.getObject()).isSameAs(document);
    }

    @Test
    @DisplayName("삭제 대상은 건너뛴다")
    void skipsDeleteTarget() {
        assertThat(processor.process(new IndexTarget(1L, 3L, null))).isNull();
    }
}
