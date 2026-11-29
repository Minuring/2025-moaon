package moaon.backend.search.indexing.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import moaon.backend.search.indexing.outbox.IndexEvent;
import moaon.backend.search.indexing.outbox.IndexEvent.Action;
import moaon.backend.search.indexing.outbox.IndexEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@DisplayName("IndexEventRepository JPQL 쿼리 테스트")
class IndexEventRepositoryTest {

    @Autowired
    private IndexEventRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("markAsProcessed: processedRevision을 requiredRevision으로 업데이트한다")
    void updateProcessedRevision() {
        // given
        IndexEvent event = IndexEvent.builder()
                .entityId(3000L)
                .action(Action.INDEXING)
                .requiredRevision(5)
                .processedRevision(2)
                .build();
        entityManager.persist(event);
        entityManager.flush();
        entityManager.clear();

        // when
        repository.markAsProcessed(event.getEntityId(), event.getRequiredRevision());
        entityManager.flush();
        entityManager.clear();

        // then
        IndexEvent found = entityManager.find(IndexEvent.class, 3000L);
        assertThat(found.getProcessedRevision()).isEqualTo(5);
    }

    @Test
    @DisplayName("markAsProcessed: 더 큰 revision이 이미 처리됐으면 낮추지 않는다")
    void doesNotLowerProcessedRevision() {
        // given
        IndexEvent stored = IndexEvent.builder()
                .entityId(3001L)
                .action(Action.INDEXING)
                .requiredRevision(5)
                .processedRevision(5)
                .build();
        entityManager.persist(stored);
        entityManager.flush();
        entityManager.clear();

        IndexEvent staleSnapshot = IndexEvent.builder()
                .entityId(3001L)
                .action(Action.INDEXING)
                .requiredRevision(3)
                .processedRevision(0)
                .build();

        // when
        repository.markAsProcessed(staleSnapshot.getEntityId(), staleSnapshot.getRequiredRevision());
        entityManager.flush();
        entityManager.clear();

        // then
        IndexEvent found = entityManager.find(IndexEvent.class, 3001L);
        assertThat(found.getProcessedRevision()).isEqualTo(5);
    }

    @Test
    @DisplayName("merge: 새로운 이벤트를 INSERT한다.")
    void insertNewEventWithMerge() {
        // given
        IndexEvent event = IndexEvent.builder()
                .entityId(4000L)
                .action(Action.INDEXING)
                .requiredRevision(1)
                .processedRevision(0)
                .build();

        // when
        repository.merge(event);
        entityManager.flush();
        entityManager.clear();

        // then
        IndexEvent found = entityManager.find(IndexEvent.class, 4000L);
        assertThat(found).isNotNull();
        assertThat(found.getEntityId()).isEqualTo(4000L);
        assertThat(found.getAction()).isEqualTo(Action.INDEXING);
    }

    @Test
    @DisplayName("incrementRequiredRevisionSince: updatedAt >= since인 이벤트의 requiredRevision을 1 증가시킨다")
    void incrementRequiredRevisionForRecentEvents() {
        // given
        LocalDateTime since = LocalDateTime.of(2024, 6, 1, 0, 0, 0);

        IndexEvent recentEvent = IndexEvent.builder()
                .entityId(7000L)
                .action(Action.INDEXING)
                .requiredRevision(2)
                .processedRevision(2)
                .updatedAt(since.plusHours(1))
                .build();

        IndexEvent oldEvent = IndexEvent.builder()
                .entityId(7001L)
                .action(Action.INDEXING)
                .requiredRevision(2)
                .processedRevision(2)
                .updatedAt(since.minusSeconds(1))
                .build();

        entityManager.persist(recentEvent);
        entityManager.persist(oldEvent);
        entityManager.flush();
        entityManager.clear();

        // when
        int count = repository.incrementRequiredRevisionSince(since);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(count).isEqualTo(1);
        assertThat(entityManager.find(IndexEvent.class, 7000L).getRequiredRevision()).isEqualTo(3);
        assertThat(entityManager.find(IndexEvent.class, 7001L).getRequiredRevision()).isEqualTo(2);
    }

    @Test
    @DisplayName("incrementRequiredRevisionSince: updatedAt == since인 경계값 이벤트도 포함된다")
    void incrementRequiredRevisionIncludesBoundary() {
        // given
        LocalDateTime since = LocalDateTime.of(2024, 6, 1, 0, 0, 0);

        IndexEvent exactEvent = IndexEvent.builder()
                .entityId(8000L)
                .action(Action.INDEXING)
                .requiredRevision(1)
                .processedRevision(1)
                .updatedAt(since)
                .build();

        entityManager.persist(exactEvent);
        entityManager.flush();
        entityManager.clear();

        // when
        repository.incrementRequiredRevisionSince(since);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(entityManager.find(IndexEvent.class, 8000L).getRequiredRevision()).isEqualTo(2);
    }

    @Test
    @DisplayName("merge: 기존 이벤트가 있으면 action을 업데이트하고 requiredRevision을 1 증가시킨다")
    void updateExistingEventWithMerge() {
        // given
        IndexEvent existing = IndexEvent.builder()
                .entityId(5000L)
                .action(Action.INDEXING)
                .requiredRevision(1)
                .processedRevision(1)
                .build();
        entityManager.persist(existing);
        entityManager.flush();

        long initialRevision = existing.getRequiredRevision();

        entityManager.clear();

        IndexEvent newEvent = IndexEvent.builder()
                .entityId(5000L)
                .action(Action.DELETED)
                .requiredRevision(1)
                .processedRevision(0)
                .build();

        // when
        repository.merge(newEvent);
        entityManager.flush();
        entityManager.clear();

        // then
        IndexEvent found = entityManager.find(IndexEvent.class, 5000L);
        assertThat(found.getRequiredRevision()).isEqualTo(initialRevision + 1);
        assertThat(found.getAction()).isEqualTo(Action.DELETED);
    }
}
