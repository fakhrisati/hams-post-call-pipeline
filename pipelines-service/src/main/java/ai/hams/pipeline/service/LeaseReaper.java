package ai.hams.pipeline.service;

import ai.hams.pipeline.repository.CallStepRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Finds steps whose lease ran out (the worker crashed or hung) and puts them back, or fails them if no attempts are left. */
@Component
public class LeaseReaper {

    private static final Logger log = LoggerFactory.getLogger(LeaseReaper.class);

    private final CallStepRepository callStepRepository;
    private final PipelineOrchestrator pipelineOrchestrator;

    /** Creates the reaper with the step repository and the orchestrator. */
    public LeaseReaper(CallStepRepository callStepRepository, PipelineOrchestrator pipelineOrchestrator) {
        this.callStepRepository = callStepRepository;
        this.pipelineOrchestrator = pipelineOrchestrator;
    }

    /** Every reaper-interval-ms: recovers up to 200 steps whose lease ran out. */
    @Scheduled(fixedDelayString = "${pipeline.reaper-interval-ms}")
    public void recoverExpiredLeases() {
        for (Long stepId : callStepRepository.findExpiredLeaseStepIds(Instant.now(), Limit.of(200))) {
            try {
                pipelineOrchestrator.expireLease(stepId);
            } catch (RuntimeException exception) {
                log.warn("could not recover step {}: {}", stepId, exception.getMessage());
            }
        }
    }
}
