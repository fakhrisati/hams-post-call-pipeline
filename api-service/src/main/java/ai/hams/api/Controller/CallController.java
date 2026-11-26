package ai.hams.api.Controller;

import ai.hams.api.Controller.dto.CallEndedRequest;
import ai.hams.api.Controller.dto.CallEndedResponse;
import ai.hams.api.Controller.dto.CallView;
import ai.hams.api.service.CallQueryService;
import ai.hams.api.service.IngestService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP endpoints for receiving a call event and reading a call. */
@RestController
public class CallController {

    private final IngestService ingest;
    private final CallQueryService query;

    /** Creates the controller with the ingest and query services. */
    public CallController(IngestService ingest, CallQueryService query) {
        this.ingest = ingest;
        this.query = query;
    }

    /** POST /calls/ended: saves the call and its steps and answers 202; a repeated call id returns created=false. */
    @PostMapping("/calls/ended")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CallEndedResponse callEnded(@Valid @RequestBody CallEndedRequest req) {
        try {
            return ingest.ingest(req);
        } catch (DataIntegrityViolationException e) {
            // Two identical events raced; the other one created the call.
            return ingest.existing(req.callId());
        }
    }

    /** GET /calls/{callId}: the call's status, results and steps. */
    @GetMapping("/calls/{callId}")
    public CallView get(@PathVariable long callId) {
        return query.get(callId);
    }
}
