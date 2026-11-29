package moaon.backend.search.indexing.outbox;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional
public interface IndexEventRepository extends Repository<IndexEvent, Long> {

    Optional<IndexEvent> findByEntityId(Long entityId);

    @Modifying
    @Query(value = """
            INSERT INTO index_event (entity_id, action, required_revision, processed_revision, updated_at)
            VALUES (:#{#e.entityId}, :#{#e.action.name()}, 1, 0, NOW())
            ON DUPLICATE KEY UPDATE
              action = VALUES(action),
              updated_at = NOW(),
              required_revision = required_revision + 1;
            """,
            nativeQuery = true
    )
    void merge(@Param("e") IndexEvent e);

    @Modifying
    @Query("UPDATE IndexEvent e SET e.processedRevision = :revision WHERE e.entityId = :entityId AND e.processedRevision < :revision")
    void markAsProcessed(@Param("entityId") long entityId, @Param("revision") long revision);

    @Modifying
    @Query("UPDATE IndexEvent e SET e.requiredRevision = e.requiredRevision + 1 WHERE e.updatedAt >= :since")
    int incrementRequiredRevisionSince(@Param("since") LocalDateTime since);
}
