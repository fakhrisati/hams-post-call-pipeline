package ai.hams.api.repo;

import ai.hams.api.entity.CallEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for calls (steps are saved through the call). */
public interface CallRepository extends JpaRepository<CallEntity, Long> {

    /**
     * Calls to re-score, locked with SELECT ... FOR UPDATE: the tenant's calls that ended inside the
     * window, are finished and have a transcript. Calls still in progress are not locked, so
     * pipeline-service can keep finishing them while the re-score runs.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from CallEntity c
            where c.tenantId = :tenantId and c.callEndedAt >= :since
              and c.status <> 'PROCESSING' and c.transcript is not null""")
    List<CallEntity> lockEligibleForRescore(@Param("tenantId") long tenantId, @Param("since") Instant since);

    @Query("""
            select count(c) from CallEntity c
            where c.tenantId = :tenantId and c.callEndedAt >= :since and c.status = 'PROCESSING'""")
    /** Number of the tenant's calls in the window that are still PROCESSING (skipped by re-score). */
    int countInProgress(@Param("tenantId") long tenantId, @Param("since") Instant since);

    @Query("""
            select count(c) from CallEntity c
            where c.tenantId = :tenantId and c.callEndedAt >= :since
              and c.status <> 'PROCESSING' and c.transcript is null""")
    /** Number of the tenant's finished calls in the window without a transcript (skipped by re-score). */
    int countNoTranscript(@Param("tenantId") long tenantId, @Param("since") Instant since);
}
