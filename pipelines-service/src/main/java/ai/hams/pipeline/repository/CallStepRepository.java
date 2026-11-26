package ai.hams.pipeline.repository;

import ai.hams.pipeline.domain.StepType;
import ai.hams.pipeline.domain.entity.CallStepEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for call_steps: claim queries, reaper and reconciler queries. */
public interface CallStepRepository extends JpaRepository<CallStepEntity, Long> {

    /** All step rows of a call, every version. */
    List<CallStepEntity> findByCallId(Long callId);

    /**
     * Next runnable provider step of one tenant, locked; rows other workers hold are skipped.
     * Live work (version 1) goes before re-score work (version 2 and up).
     */
    @Query(nativeQuery = true, value = """
            SELECT * FROM call_steps
            WHERE status = 'READY' AND step_type IN (:stepTypes) AND tenant_id = :tenantId
              AND next_run_at <= :now AND (locked_until IS NULL OR locked_until < :now)
            ORDER BY step_version, next_run_at
            LIMIT 1
            FOR UPDATE SKIP LOCKED""")
    Optional<CallStepEntity> findNextRunnableStepOfTenant(@Param("stepTypes") List<String> stepTypes,
                                                          @Param("tenantId") long tenantId,
                                                          @Param("now") Instant now);

    /** Next runnable step of these types for any tenant, locked; rows other workers hold are skipped. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM call_steps
            WHERE status = 'READY' AND step_type IN (:stepTypes)
              AND next_run_at <= :now AND (locked_until IS NULL OR locked_until < :now)
            ORDER BY next_run_at
            LIMIT 1
            FOR UPDATE SKIP LOCKED""")
    Optional<CallStepEntity> findNextRunnableStep(@Param("stepTypes") List<String> stepTypes,
                                                  @Param("now") Instant now);

    /** Tenants with a provider step ready to run now (used to rebuild the Redis ring). */
    @Query("""
            select distinct callStepEntity.tenantId from CallStepEntity callStepEntity
            where callStepEntity.status = ai.hams.pipeline.domain.StepStatus.READY
              and callStepEntity.stepType in :stepTypes and callStepEntity.nextRunAt <= :now""")
    List<Long> findTenantsWithRunnableSteps(@Param("stepTypes") List<StepType> stepTypes, @Param("now") Instant now);

    /** Steps still IN_PROGRESS after their lease ended: the worker crashed or hung. */
    @Query("""
            select callStepEntity.id from CallStepEntity callStepEntity
            where callStepEntity.status = ai.hams.pipeline.domain.StepStatus.IN_PROGRESS
              and callStepEntity.lockedUntil < :now""")
    List<Long> findExpiredLeaseStepIds(@Param("now") Instant now, Limit limit);

    /** The call id of a step. */
    @Query("select callStepEntity.callId from CallStepEntity callStepEntity where callStepEntity.id = :stepId")
    Long findCallIdByStepId(@Param("stepId") long stepId);
}
