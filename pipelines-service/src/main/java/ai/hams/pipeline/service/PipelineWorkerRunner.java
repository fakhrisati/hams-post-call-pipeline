package ai.hams.pipeline.service;

import ai.hams.pipeline.client.FakeServiceClient;
import ai.hams.pipeline.client.StepCallException;
import ai.hams.pipeline.domain.entity.CallEntity;
import ai.hams.pipeline.domain.entity.CallStepEntity;
import ai.hams.pipeline.repository.CallRepository;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * The worker threads of this process (virtual threads). Provider workers take a permit from the
 * Redis gatekeeper first and then claim a step of the tenant the permit was given for. Side-effect
 * workers (CRM, WEBHOOK) claim any ready step; they don't use the provider account.
 */
@Component
public class PipelineWorkerRunner {

    private static final Logger log = LoggerFactory.getLogger(PipelineWorkerRunner.class);

    @Value("${pipeline.provider-workers}")
    private int providerWorkers;

    @Value("${pipeline.side-effect-workers}")
    private int sideEffectWorkers;

    @Value("${pipeline.poll-idle-ms}")
    private long pollIdleMs;

    private final StepClaimService stepClaimService;
    private final RedisLlmFairGatekeeper redisLlmFairGatekeeper;
    private final PipelineOrchestrator pipelineOrchestrator;
    private final FakeServiceClient fakeServiceClient;
    private final CallRepository callRepository;

    private volatile boolean running = true;

    /** Creates the runner with everything a worker needs. */
    public PipelineWorkerRunner(StepClaimService stepClaimService, RedisLlmFairGatekeeper redisLlmFairGatekeeper,
                                PipelineOrchestrator pipelineOrchestrator, FakeServiceClient fakeServiceClient,
                                CallRepository callRepository) {
        this.stepClaimService = stepClaimService;
        this.redisLlmFairGatekeeper = redisLlmFairGatekeeper;
        this.pipelineOrchestrator = pipelineOrchestrator;
        this.fakeServiceClient = fakeServiceClient;
        this.callRepository = callRepository;
    }

    /** Starts the provider and side-effect worker threads once the application is ready. */
    @EventListener(ApplicationReadyEvent.class)
    public void startWorkers() {
        for (int number = 1; number <= providerWorkers; number++) {
            Thread.ofVirtual().name("provider-worker-" + number).start(() -> runLoop(true));
        }
        for (int number = 1; number <= sideEffectWorkers; number++) {
            Thread.ofVirtual().name("side-effect-worker-" + number).start(() -> runLoop(false));
        }
        log.info("started {} provider workers and {} side-effect workers", providerWorkers, sideEffectWorkers);
    }

    /** Asks every worker loop to stop when the application shuts down. */
    @PreDestroy
    public void stopWorkers() {
        running = false;
    }

    /** One worker thread: runs steps one after another, sleeps when there is no work or after an error. */
    private void runLoop(boolean providerWorker) {
        while (running) {
            try {
                boolean foundWork = providerWorker ? runNextProviderStep() : runNextSideEffectStep();
                if (!foundWork) {
                    sleepWhenIdle();
                }
            } catch (Exception exception) {
                // e.g. database or Redis down; a claimed step is recovered by the reaper after its lease
                log.error("worker error: {}", exception.getMessage());
                sleepWhenIdle();
            }
        }
    }

    /** @return false when no permit was available (limit reached or no tenant waiting) */
    private boolean runNextProviderStep() {
        String permitId = UUID.randomUUID().toString();
        Long tenantId = redisLlmFairGatekeeper.acquirePermit(permitId);
        if (tenantId == null) {
            return false;
        }
        Optional<CallStepEntity> claimedStep;
        try {
            claimedStep = stepClaimService.claimProviderStep(tenantId);
        } catch (RuntimeException exception) {
            redisLlmFairGatekeeper.returnUnusedPermit(permitId);
            throw exception;
        }
        if (claimedStep.isEmpty()) {
            // The tenant has nothing to run now: give the permit back and take the tenant off the ring.
            redisLlmFairGatekeeper.returnUnusedPermit(permitId);
            redisLlmFairGatekeeper.deactivateTenant(tenantId);
            return true;
        }
        runStep(claimedStep.get(), permitId);
        return true;
    }

    /** @return false when no CRM or WEBHOOK step is ready */
    private boolean runNextSideEffectStep() {
        Optional<CallStepEntity> claimedStep = stepClaimService.claimSideEffectStep();
        if (claimedStep.isEmpty()) {
            return false;
        }
        runStep(claimedStep.get(), null);
        return true;
    }

    /** Calls fake-service and records the result. {@code permitId} is null for CRM and WEBHOOK. */
    private void runStep(CallStepEntity claimedStep, String permitId) {
        MDC.put("callId", String.valueOf(claimedStep.getCallId()));
        MDC.put("tenantId", String.valueOf(claimedStep.getTenantId()));
        MDC.put("step", claimedStep.getStepType() + ":v" + claimedStep.getStepVersion()
                + " attempt=" + claimedStep.getAttempts());
        boolean timedOut = false;
        try {
            CallEntity callEntity = callRepository.findById(claimedStep.getCallId()).orElseThrow();
            boolean providerStepReady = switch (claimedStep.getStepType()) {
                case TRANSCRIBE -> pipelineOrchestrator.onTranscribeCompleted(claimedStep,
                        fakeServiceClient.transcribe(callEntity, claimedStep));
                case SUMMARIZE -> pipelineOrchestrator.onSummarizeCompleted(claimedStep,
                        fakeServiceClient.summarize(callEntity, claimedStep));
                case SCORE -> pipelineOrchestrator.onScoreCompleted(claimedStep,
                        fakeServiceClient.score(callEntity, claimedStep));
                case CRM -> {
                    fakeServiceClient.updateCrm(callEntity, claimedStep);
                    yield pipelineOrchestrator.onSideEffectCompleted(claimedStep);
                }
                case WEBHOOK -> {
                    fakeServiceClient.sendWebhook(callEntity, claimedStep);
                    yield pipelineOrchestrator.onSideEffectCompleted(claimedStep);
                }
            };
            if (providerStepReady) {
                redisLlmFairGatekeeper.activateTenant(claimedStep.getTenantId());
            }
        } catch (StepCallException stepCallException) {
            timedOut = stepCallException.isTimedOut();
            // Only a 429 from the shared provider pauses the provider workers; a CRM/webhook 429 does not.
            if (stepCallException.isThrottled() && StepClaimService.PROVIDER_STEPS.contains(claimedStep.getStepType())) {
                redisLlmFairGatekeeper.startCooldown();
            }
            pipelineOrchestrator.onStepFailed(claimedStep, stepCallException);
        } finally {
            // A timed-out request may still be running at the provider, so its permit is left to
            // expire on its own (permit-ttl-ms) instead of letting another request start now.
            if (permitId != null && !timedOut) {
                redisLlmFairGatekeeper.releasePermit(permitId);
            }
            MDC.clear();
        }
    }

    /** Waits poll-idle-ms before looking for work again. */
    private void sleepWhenIdle() {
        try {
            Thread.sleep(pollIdleMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }
}
