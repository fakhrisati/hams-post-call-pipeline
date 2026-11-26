package ai.hams.pipeline.service;

import ai.hams.pipeline.client.StepCallException;
import ai.hams.pipeline.domain.CallStatus;
import ai.hams.pipeline.domain.StepStatus;
import ai.hams.pipeline.domain.StepType;
import ai.hams.pipeline.domain.entity.CallEntity;
import ai.hams.pipeline.domain.entity.CallStepEntity;
import ai.hams.pipeline.repository.CallRepository;
import ai.hams.pipeline.repository.CallStepRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything that happens to a step after it was claimed: success, retry, failure and lease expiry.
 * Each method locks the call row first, then changes the steps, the call results and the call
 * status in one transaction.
 *
 * <p>Fencing: a worker may only finish a step that is still IN_PROGRESS with the {@code attempts}
 * value of its own claim. If the lease expired and another worker claimed the step again,
 * {@code attempts} has changed and the late result is dropped.
 *
 * <p>Step order: TRANSCRIBE, then SUMMARIZE and SCORE in parallel, then CRM and WEBHOOK in parallel
 * (see {@link #dependsOn}). Which steps a call has is fixed by the rows api-service created.
 */
@Service
public class PipelineOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(PipelineOrchestrator.class);

    @Value("${pipeline.max-attempts}")
    private int providerMaxAttempts;

    @Value("${pipeline.base-backoff-ms}")
    private long providerBaseBackoffMs;

    @Value("${pipeline.max-backoff-ms}")
    private long providerMaxBackoffMs;

    @Value("${pipeline.side-effect-max-attempts}")
    private int sideEffectMaxAttempts;

    @Value("${pipeline.side-effect-base-backoff-ms}")
    private long sideEffectBaseBackoffMs;

    @Value("${pipeline.side-effect-max-backoff-ms}")
    private long sideEffectMaxBackoffMs;

    @Value("${pipeline.throttle-deadline-minutes}")
    private long throttleDeadlineMinutes;

    @Value("${pipeline.llm.cooldown-ms}")
    private long cooldownMs;

    private final CallRepository callRepository;
    private final CallStepRepository callStepRepository;

    /** Creates the orchestrator with the call and step repositories. */
    public PipelineOrchestrator(CallRepository callRepository, CallStepRepository callStepRepository) {
        this.callRepository = callRepository;
        this.callStepRepository = callStepRepository;
    }

    /** @return true if a provider step of this call became READY (the worker then adds the tenant to the ring) */
    @Transactional
    public boolean onTranscribeCompleted(CallStepEntity claimedStep, String transcript) {
        CallEntity callEntity = callRepository.lockById(claimedStep.getCallId());
        List<CallStepEntity> callSteps = callStepRepository.findByCallId(callEntity.getId());
        if (!markCompleted(callSteps, claimedStep)) {
            return false;
        }
        callEntity.setTranscript(transcript);
        return finishTransition(callEntity, callSteps, claimedStep.getStepVersion());
    }

    /** SUMMARIZE succeeded: saves the summary and unlocks the next steps. */
    @Transactional
    public boolean onSummarizeCompleted(CallStepEntity claimedStep, String summary) {
        CallEntity callEntity = callRepository.lockById(claimedStep.getCallId());
        List<CallStepEntity> callSteps = callStepRepository.findByCallId(callEntity.getId());
        if (!markCompleted(callSteps, claimedStep)) {
            return false;
        }
        callEntity.setSummary(summary);
        return finishTransition(callEntity, callSteps, claimedStep.getStepVersion());
    }

    /** SCORE succeeded: saves the score (active version only) and unlocks the next steps. */
    @Transactional
    public boolean onScoreCompleted(CallStepEntity claimedStep, int score) {
        CallEntity callEntity = callRepository.lockById(claimedStep.getCallId());
        List<CallStepEntity> callSteps = callStepRepository.findByCallId(callEntity.getId());
        if (!markCompleted(callSteps, claimedStep)) {
            return false;
        }
        // Only the active scoring version may write the score.
        if (callEntity.getScoringVersion().equals(claimedStep.getStepVersion())) {
            callEntity.setScore(score);
        }
        return finishTransition(callEntity, callSteps, claimedStep.getStepVersion());
    }

    /** CRM or WEBHOOK finished; they have no result to save. */
    @Transactional
    public boolean onSideEffectCompleted(CallStepEntity claimedStep) {
        CallEntity callEntity = callRepository.lockById(claimedStep.getCallId());
        List<CallStepEntity> callSteps = callStepRepository.findByCallId(callEntity.getId());
        if (!markCompleted(callSteps, claimedStep)) {
            return false;
        }
        return finishTransition(callEntity, callSteps, claimedStep.getStepVersion());
    }

    /**
     * Handles a failed HTTP call:
     * <ul>
     *   <li>429 from the provider: back-pressure, not a failure. The attempt is given back and the step waits for the
     *       cooldown. After the throttle deadline (from the step's creation) it fails, so it can't wait forever.</li>
     *   <li>retryable error (5xx, timeout, connection, or a 429 from CRM/webhook) with attempts left:
     *       READY again after exponential backoff with jitter.</li>
     *   <li>otherwise (other 4xx, or no attempts left): FAILED, and the steps that needed it are failed as skipped.</li>
     * </ul>
     */
    @Transactional
    public void onStepFailed(CallStepEntity claimedStep, StepCallException stepCallException) {
        CallEntity callEntity = callRepository.lockById(claimedStep.getCallId());
        List<CallStepEntity> callSteps = callStepRepository.findByCallId(callEntity.getId());
        CallStepEntity callStepEntity = findStepOwnedByWorker(callSteps, claimedStep);
        if (callStepEntity == null) {
            return;
        }
        Instant now = Instant.now();
        String error = stepCallException.getMessage();

        // A 429 from CRM/webhook is not about the shared provider: it falls through to the normal backoff below.
        boolean providerThrottled = stepCallException.isThrottled()
                && StepClaimService.PROVIDER_STEPS.contains(callStepEntity.getStepType());
        if (providerThrottled) {
            Instant throttleDeadline = callStepEntity.getCreatedAt().plus(Duration.ofMinutes(throttleDeadlineMinutes));
            if (now.isBefore(throttleDeadline)) {
                long waitMs = cooldownMs + ThreadLocalRandom.current().nextLong(cooldownMs + 1);
                callStepEntity.setAttempts(callStepEntity.getAttempts() - 1);
                setReadyAgain(callStepEntity, now.plusMillis(waitMs), error);
                log.warn("step throttled, retry in {} ms without using an attempt", waitMs);
                return;
            }
            markFailed(callEntity, callSteps, callStepEntity, error + " (throttled past the deadline)");
            return;
        }

        int maxAttempts = maxAttempts(callStepEntity.getStepType());
        if (stepCallException.isRetryable() && callStepEntity.getAttempts() < maxAttempts) {
            long waitMs = backoffMs(callStepEntity.getStepType(), callStepEntity.getAttempts());
            setReadyAgain(callStepEntity, now.plusMillis(waitMs), error);
            log.warn("step failed attempt={}/{}, retry in {} ms: {}",
                    callStepEntity.getAttempts(), maxAttempts, waitMs, error);
            return;
        }
        markFailed(callEntity, callSteps, callStepEntity, error);
    }

    /**
     * Called by the reaper for a step whose lease ran out (the worker crashed or hung). The attempt
     * counts: READY again if attempts are left, otherwise FAILED.
     */
    @Transactional
    public void expireLease(long stepId) {
        Long callId = callStepRepository.findCallIdByStepId(stepId);
        CallEntity callEntity = callRepository.lockById(callId);
        List<CallStepEntity> callSteps = callStepRepository.findByCallId(callId);
        CallStepEntity callStepEntity = findStep(callSteps, stepId);
        Instant now = Instant.now();

        boolean stillExpired = callStepEntity.getStatus() == StepStatus.IN_PROGRESS
                && callStepEntity.getLockedUntil() != null
                && callStepEntity.getLockedUntil().isBefore(now);
        if (!stillExpired) {
            return; // finished or claimed again since the reaper looked
        }
        if (callStepEntity.getAttempts() < maxAttempts(callStepEntity.getStepType())) {
            setReadyAgain(callStepEntity, now, "lease expired");
            log.warn("lease expired callId={} step={} attempts={}, step is READY again",
                    callId, callStepEntity.getStepType(), callStepEntity.getAttempts());
        } else {
            markFailed(callEntity, callSteps, callStepEntity, "lease expired, no attempts left");
        }
    }

    /** @return false if the worker no longer owns the step (its result is dropped) */
    private boolean markCompleted(List<CallStepEntity> callSteps, CallStepEntity claimedStep) {
        CallStepEntity callStepEntity = findStepOwnedByWorker(callSteps, claimedStep);
        if (callStepEntity == null) {
            return false;
        }
        callStepEntity.setStatus(StepStatus.COMPLETED);
        callStepEntity.setLockedUntil(null);
        callStepEntity.setLastError(null);
        log.info("step completed attempt={}", claimedStep.getAttempts());
        return true;
    }

    /** After a step completed: unlocks waiting steps and updates the call status. */
    private boolean finishTransition(CallEntity callEntity, List<CallStepEntity> callSteps, int version) {
        boolean providerStepReady = updatePendingSteps(callSteps, version);
        updateCallStatus(callEntity, callSteps);
        return providerStepReady;
    }

    /** Puts the step back to READY to run at nextRunAt, and records the error. */
    private void setReadyAgain(CallStepEntity callStepEntity, Instant nextRunAt, String error) {
        callStepEntity.setStatus(StepStatus.READY);
        callStepEntity.setNextRunAt(nextRunAt);
        callStepEntity.setLockedUntil(null);
        callStepEntity.setLastError(truncate(error));
    }

    /** Fails the step for good, skips the steps that need it and updates the call status. */
    private void markFailed(CallEntity callEntity, List<CallStepEntity> callSteps,
                            CallStepEntity callStepEntity, String error) {
        callStepEntity.setStatus(StepStatus.FAILED);
        callStepEntity.setLockedUntil(null);
        callStepEntity.setLastError(truncate(error));
        log.error("step failed for good callId={} step={} attempts={}: {}",
                callEntity.getId(), callStepEntity.getStepType(), callStepEntity.getAttempts(), error);
        updatePendingSteps(callSteps, callStepEntity.getStepVersion());
        updateCallStatus(callEntity, callSteps);
    }

    /**
     * Moves PENDING steps of this version forward: READY when every step they wait for is
     * COMPLETED, FAILED as skipped when one of them failed. Repeats until nothing changes, so a
     * skip also reaches the steps after it.
     *
     * @return true if a provider step became READY
     */
    private boolean updatePendingSteps(List<CallStepEntity> callSteps, int version) {
        boolean providerStepReady = false;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (CallStepEntity pendingStep : callSteps) {
                if (pendingStep.getStepVersion() != version || pendingStep.getStatus() != StepStatus.PENDING) {
                    continue;
                }
                StepType failedDependency = null;
                boolean allDependenciesCompleted = true;
                for (StepType dependency : dependsOn(pendingStep.getStepType())) {
                    StepStatus dependencyStatus = dependencyStatus(callSteps, version, dependency);
                    if (dependencyStatus == StepStatus.FAILED) {
                        failedDependency = dependency;
                    }
                    if (dependencyStatus != StepStatus.COMPLETED) {
                        allDependenciesCompleted = false;
                    }
                }
                if (failedDependency != null) {
                    pendingStep.setStatus(StepStatus.FAILED);
                    pendingStep.setLastError("skipped: " + failedDependency + " failed");
                    changed = true;
                } else if (allDependenciesCompleted) {
                    pendingStep.setStatus(StepStatus.READY);
                    pendingStep.setNextRunAt(Instant.now());
                    providerStepReady |= StepClaimService.PROVIDER_STEPS.contains(pendingStep.getStepType());
                    changed = true;
                }
            }
        }
        return providerStepReady;
    }

    /** The steps a step waits for. */
    private List<StepType> dependsOn(StepType stepType) {
        return switch (stepType) {
            case TRANSCRIBE -> List.of();
            case SUMMARIZE, SCORE -> List.of(StepType.TRANSCRIBE);
            case CRM, WEBHOOK -> List.of(StepType.SUMMARIZE, StepType.SCORE);
        };
    }

    /**
     * Status of a dependency for steps of this version:
     * <ul>
     *   <li>a row of that type in this version: its status;</li>
     *   <li>no row in this version (re-score has no TRANSCRIBE or SUMMARIZE row): COMPLETED if an
     *       earlier version completed it, FAILED if rows exist but none completed;</li>
     *   <li>no row of that type at all (a step added after this call was created): satisfied.</li>
     * </ul>
     */
    private StepStatus dependencyStatus(List<CallStepEntity> callSteps, int version, StepType dependency) {
        boolean anyRowOfType = false;
        for (CallStepEntity callStepEntity : callSteps) {
            if (callStepEntity.getStepType() != dependency) {
                continue;
            }
            if (callStepEntity.getStepVersion() == version) {
                return callStepEntity.getStatus();
            }
            anyRowOfType = true;
        }
        if (!anyRowOfType) {
            return StepStatus.COMPLETED;
        }
        boolean completedInEarlierVersion = callSteps.stream().anyMatch(callStepEntity ->
                callStepEntity.getStepType() == dependency && callStepEntity.getStatus() == StepStatus.COMPLETED);
        return completedInEarlierVersion ? StepStatus.COMPLETED : StepStatus.FAILED;
    }

    /**
     * When every step of the active version is COMPLETED or FAILED: COMPLETED if all completed,
     * FAILED if TRANSCRIBE failed (nothing could run), otherwise PARTIAL_FAILURE.
     */
    private void updateCallStatus(CallEntity callEntity, List<CallStepEntity> callSteps) {
        List<CallStepEntity> activeSteps = callSteps.stream()
                .filter(callStepEntity -> callStepEntity.getStepVersion().equals(callEntity.getScoringVersion()))
                .toList();
        boolean allFinal = activeSteps.stream().allMatch(callStepEntity ->
                callStepEntity.getStatus() == StepStatus.COMPLETED || callStepEntity.getStatus() == StepStatus.FAILED);
        if (!allFinal) {
            return;
        }
        boolean allCompleted = activeSteps.stream()
                .allMatch(callStepEntity -> callStepEntity.getStatus() == StepStatus.COMPLETED);
        boolean transcribeFailed = activeSteps.stream()
                .anyMatch(callStepEntity -> callStepEntity.getStepType() == StepType.TRANSCRIBE
                        && callStepEntity.getStatus() == StepStatus.FAILED);

        CallStatus callStatus;
        if (allCompleted) {
            callStatus = CallStatus.COMPLETED;
        } else if (transcribeFailed) {
            callStatus = CallStatus.FAILED;
        } else {
            callStatus = CallStatus.PARTIAL_FAILURE;
        }
        callEntity.setStatus(callStatus);
        log.info("call finished callId={} status={}", callEntity.getId(), callStatus);
    }

    /** The claimed step, or null if this worker no longer owns it. */
    private CallStepEntity findStepOwnedByWorker(List<CallStepEntity> callSteps, CallStepEntity claimedStep) {
        CallStepEntity callStepEntity = findStep(callSteps, claimedStep.getId());
        boolean ownedByWorker = callStepEntity.getStatus() == StepStatus.IN_PROGRESS
                && callStepEntity.getAttempts().equals(claimedStep.getAttempts());
        if (!ownedByWorker) {
            log.warn("lease lost (status={}, attempts={} but claimed with {}), result dropped",
                    callStepEntity.getStatus(), callStepEntity.getAttempts(), claimedStep.getAttempts());
            return null;
        }
        return callStepEntity;
    }

    /** The step with this id from the call's steps. */
    private CallStepEntity findStep(List<CallStepEntity> callSteps, long stepId) {
        return callSteps.stream()
                .filter(callStepEntity -> callStepEntity.getId() == stepId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("step " + stepId + " not found"));
    }

    /** Max attempts: 5 for provider steps, 8 for CRM and WEBHOOK (configurable). */
    private int maxAttempts(StepType stepType) {
        return StepClaimService.PROVIDER_STEPS.contains(stepType) ? providerMaxAttempts : sideEffectMaxAttempts;
    }

    /** min(base * 2^(attempts-1), max) plus a random jitter of up to half of it. */
    private long backoffMs(StepType stepType, int attempts) {
        boolean providerStep = StepClaimService.PROVIDER_STEPS.contains(stepType);
        long baseMs = providerStep ? providerBaseBackoffMs : sideEffectBaseBackoffMs;
        long maxMs = providerStep ? providerMaxBackoffMs : sideEffectMaxBackoffMs;
        long delayMs = Math.min(baseMs << Math.min(Math.max(attempts - 1, 0), 20), maxMs);
        return delayMs + ThreadLocalRandom.current().nextLong(delayMs / 2 + 1);
    }

    /** Cuts an error message to 2,000 characters for last_error. */
    private String truncate(String text) {
        return text == null || text.length() <= 2000 ? text : text.substring(0, 2000);
    }
}
