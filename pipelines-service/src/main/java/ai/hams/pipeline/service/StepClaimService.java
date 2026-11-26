package ai.hams.pipeline.service;

import ai.hams.pipeline.domain.StepStatus;
import ai.hams.pipeline.domain.StepType;
import ai.hams.pipeline.domain.entity.CallStepEntity;
import ai.hams.pipeline.repository.CallStepRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Claims one READY step: locks it with FOR UPDATE SKIP LOCKED, sets IN_PROGRESS, adds one to
 * {@code attempts} and gives the worker a lease ({@code locked_until}). The returned entity carries
 * the new {@code attempts}; it proves later that the worker still owns the step.
 */
@Service
public class StepClaimService {

    /** Steps that call the shared speech/LLM provider account; they go through the Redis limiter. */
    public static final List<StepType> PROVIDER_STEPS = List.of(StepType.TRANSCRIBE, StepType.SUMMARIZE, StepType.SCORE);
    public static final List<StepType> SIDE_EFFECT_STEPS = List.of(StepType.CRM, StepType.WEBHOOK);

    private static final List<String> PROVIDER_STEP_NAMES = PROVIDER_STEPS.stream().map(StepType::name).toList();
    private static final List<String> SIDE_EFFECT_STEP_NAMES = SIDE_EFFECT_STEPS.stream().map(StepType::name).toList();

    @Value("${pipeline.lease-seconds}")
    private long leaseSeconds;

    private final CallStepRepository callStepRepository;

    /** Creates the service with the step repository. */
    public StepClaimService(CallStepRepository callStepRepository) {
        this.callStepRepository = callStepRepository;
    }

    /** A TRANSCRIBE, SUMMARIZE or SCORE step of this tenant, or empty if it has none to run now. */
    @Transactional
    public Optional<CallStepEntity> claimProviderStep(long tenantId) {
        Instant now = Instant.now();
        return callStepRepository.findNextRunnableStepOfTenant(PROVIDER_STEP_NAMES, tenantId, now)
                .map(callStepEntity -> markInProgress(callStepEntity, now));
    }

    /** A CRM or WEBHOOK step of any tenant, or empty if there is none to run now. */
    @Transactional
    public Optional<CallStepEntity> claimSideEffectStep() {
        Instant now = Instant.now();
        return callStepRepository.findNextRunnableStep(SIDE_EFFECT_STEP_NAMES, now)
                .map(callStepEntity -> markInProgress(callStepEntity, now));
    }

    /** Takes the step: IN_PROGRESS, attempts + 1 and a lease of lease-seconds. */
    private CallStepEntity markInProgress(CallStepEntity callStepEntity, Instant now) {
        callStepEntity.setStatus(StepStatus.IN_PROGRESS);
        callStepEntity.setAttempts(callStepEntity.getAttempts() + 1);
        callStepEntity.setLockedUntil(now.plusSeconds(leaseSeconds));
        return callStepEntity;
    }
}
