package ai.hams.api.service;

import ai.hams.api.Controller.dto.RescoreResponse;
import ai.hams.api.entity.CallEntity;
import ai.hams.api.model.CallStatus;
import ai.hams.api.model.StepStatus;
import ai.hams.api.model.StepType;
import ai.hams.api.repo.CallRepository;

import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Re-scores a tenant's calls from the last 30 days: each eligible call gets scoring_version + 1 and
 * new SCORE (READY) and WEBHOOK (PENDING) rows at that version. Never creates TRANSCRIBE rows; the
 * stored transcript is reused. Eligible = finished (not PROCESSING) and has a transcript.
 */
@Service
public class RescoreService {

    private static final Logger log = LoggerFactory.getLogger(RescoreService.class);

    @Value("${hams.rescore-window-days}")
    private int windowDays;

    private final CallRepository calls;

    /** Creates the service with the call repository. */
    public RescoreService(CallRepository calls) {
        this.calls = calls;
    }

    /** Queues a new SCORE and WEBHOOK version for each eligible call of the tenant and returns the counts. */
    @Transactional
    public RescoreResponse rescore(long tenantId) {
        Instant since = Instant.now().minus(Duration.ofDays(windowDays));
        int inProgress = calls.countInProgress(tenantId, since);
        int noTranscript = calls.countNoTranscript(tenantId, since);
        int queued = 0;
        for (CallEntity c : calls.lockEligibleForRescore(tenantId, since)) {
            int newVersion = c.getScoringVersion() + 1;
            c.setScoringVersion(newVersion);
            c.setStatus(CallStatus.PROCESSING.name());
            // Only SCORE and WEBHOOK run again; the stored transcript and summary are reused.
            c.addStep(StepType.SCORE, newVersion, StepStatus.READY);
            c.addStep(StepType.WEBHOOK, newVersion, StepStatus.PENDING);
            queued++;
        }
        log.info("rescore tenantId={} queued={} skippedInProgress={} skippedNoTranscript={}",
                tenantId, queued, inProgress, noTranscript);
        return new RescoreResponse(tenantId, queued, new RescoreResponse.Skipped(inProgress, noTranscript));
    }
}
