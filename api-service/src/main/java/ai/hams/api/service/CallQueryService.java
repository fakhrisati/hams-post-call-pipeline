package ai.hams.api.service;

import ai.hams.api.Controller.dto.CallView;
import ai.hams.api.Controller.dto.StepView;
import ai.hams.api.entity.CallEntity;
import ai.hams.api.model.CallStatus;
import ai.hams.api.repo.CallRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads a call and its steps for GET /calls/{callId}. */
@Service
public class CallQueryService {

    private final CallRepository calls;

    /** Creates the service with the call repository. */
    public CallQueryService(CallRepository calls) {
        this.calls = calls;
    }

    /** The call with every step row, ordered by version, then step order (see {@code @OrderBy} on the relation). */
    @Transactional(readOnly = true)
    public CallView get(long callId) {
        CallEntity c = calls.findById(callId).orElseThrow(() -> new NotFoundException("call not found"));
        boolean isFinal = CallStatus.valueOf(c.getStatus()).isFinal();
        var stepViews = c.getSteps().stream().map(s -> new StepView(
                s.getStepType(), s.getStepVersion(), s.getStatus(), s.getAttempts(),
                s.getLastError(), s.getNextRunAt(), s.getUpdatedAt())).toList();
        return new CallView(c.getId(), c.getTenantId(), c.getStatus(), c.getScoringVersion(), c.getTranscript(),
                c.getSummary(), c.getScore(), c.getCreatedAt(), isFinal ? c.getUpdatedAt() : null, stepViews);
    }
}
