package ai.hams.api.service;

import ai.hams.api.Controller.dto.CallEndedRequest;
import ai.hams.api.Controller.dto.CallEndedResponse;
import ai.hams.api.entity.CallEntity;
import ai.hams.api.model.CallStatus;
import ai.hams.api.model.StepStatus;
import ai.hams.api.model.StepType;
import ai.hams.api.repo.CallRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saves new calls from POST /calls/ended. */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    private final CallRepository calls;

    /** Creates the service with the call repository. */
    public IngestService(CallRepository calls) {
        this.calls = calls;
    }

  
    @Transactional
    public CallEndedResponse ingest(CallEndedRequest req) {
        var existing = calls.findById(req.callId());
        if (existing.isPresent()) {
            return new CallEndedResponse(req.callId(), existing.get().getStatus(), false);
        }
        CallEntity call = new CallEntity(req.callId(), req.tenantId(), req.recordingLink(),
                req.callEndedAt(), CallStatus.PROCESSING.name());
        // Version 1 gets all five steps. TRANSCRIBE can start now; the rest wait for their inputs.
        call.addStep(StepType.TRANSCRIBE, 1, StepStatus.READY);
        call.addStep(StepType.SUMMARIZE, 1, StepStatus.PENDING);
        call.addStep(StepType.SCORE, 1, StepStatus.PENDING);
        call.addStep(StepType.CRM, 1, StepStatus.PENDING);
        call.addStep(StepType.WEBHOOK, 1, StepStatus.PENDING);
        calls.saveAndFlush(call);
        log.info("call ingested callId={} tenantId={}", req.callId(), req.tenantId());
        return new CallEndedResponse(req.callId(), CallStatus.PROCESSING.name(), true);
    }

    /** Answer for a call that already exists (repeated event): its current status, created=false. */
    @Transactional(readOnly = true)
    public CallEndedResponse existing(long callId) {
        String status = calls.findById(callId).map(CallEntity::getStatus).orElse(CallStatus.PROCESSING.name());
        return new CallEndedResponse(callId, status, false);
    }
}
