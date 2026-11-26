package ai.hams.pipeline.service;

import ai.hams.pipeline.repository.CallStepRepository;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every few seconds, adds to the ring every tenant that has a provider step ready in MySQL. This is
 * how new calls (api-service does not use Redis), retries after backoff and expired leases reach the
 * ring, and it rebuilds the ring if Redis loses its data.
 */
@Component
public class TenantRingReconciler {

    private final CallStepRepository callStepRepository;
    private final RedisLlmFairGatekeeper redisLlmFairGatekeeper;

    /** Creates the reconciler with the step repository and the gatekeeper. */
    public TenantRingReconciler(CallStepRepository callStepRepository, RedisLlmFairGatekeeper redisLlmFairGatekeeper) {
        this.callStepRepository = callStepRepository;
        this.redisLlmFairGatekeeper = redisLlmFairGatekeeper;
    }

    /** Adds every tenant with a READY provider step in MySQL to the Redis ring. */
    @Scheduled(fixedDelayString = "${pipeline.reconciler-interval-ms}")
    public void addTenantsWithReadyProviderSteps() {
        for (Long tenantId : callStepRepository.findTenantsWithRunnableSteps(StepClaimService.PROVIDER_STEPS, Instant.now())) {
            redisLlmFairGatekeeper.activateTenant(tenantId);
        }
    }
}
