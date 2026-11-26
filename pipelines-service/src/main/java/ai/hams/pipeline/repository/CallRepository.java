package ai.hams.pipeline.repository;

import ai.hams.pipeline.domain.entity.CallEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for calls. */
public interface CallRepository extends JpaRepository<CallEntity, Long> {

    /**
     * SELECT ... FOR UPDATE on the call. Every change after a claim (complete, retry, fail, lease
     * expiry) locks the call first, so two steps of one call finishing at the same moment are
     * handled one after the other and the next steps are unlocked exactly once.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select callEntity from CallEntity callEntity where callEntity.id = :callId")
    CallEntity lockById(@Param("callId") long callId);
}
