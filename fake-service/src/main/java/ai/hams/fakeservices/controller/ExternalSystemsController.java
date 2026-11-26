package ai.hams.fakeservices.controller;

import ai.hams.fakeservices.config.FakeProperties;
import ai.hams.fakeservices.model.StepRequests.SideEffectRequest;
import ai.hams.fakeservices.service.FakeStats;
import ai.hams.fakeservices.service.FaultException;
import ai.hams.fakeservices.service.FaultSimulator;
import ai.hams.fakeservices.service.SideEffectStore;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Fake tenant CRM and webhook receiver: systems we don't control, sometimes slow or down. */
@RestController
public class ExternalSystemsController {

    private final FakeProperties fakeProperties;
    private final FaultSimulator faultSimulator;
    private final SideEffectStore sideEffectStore;
    private final FakeStats fakeStats;

    /** Creates the controller with the settings, fault simulator, side-effect store and counters. */
    public ExternalSystemsController(FakeProperties fakeProperties, FaultSimulator faultSimulator,
                                     SideEffectStore sideEffectStore, FakeStats fakeStats) {
        this.fakeProperties = fakeProperties;
        this.faultSimulator = faultSimulator;
        this.sideEffectStore = sideEffectStore;
        this.fakeStats = fakeStats;
    }

    /**
     * Saves the summary under the Idempotency-Key. Sometimes it saves and still answers 500
     * ("save then error"); the retry with the same key answers 200 with duplicate=true and saves nothing new.
     */
    @PostMapping("/crm/update")
    public Map<String, Object> updateCrm(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                         @RequestBody SideEffectRequest sideEffectRequest) throws InterruptedException {
        fakeStats.countRequest("/crm/update");
        String key = requireKey(idempotencyKey);
        faultSimulator.simulateExternalSystemCall(fakeProperties.getCrmSlowRate(), fakeProperties.getCrmErrorRate());

        boolean savedNow = sideEffectStore.saveCrmUpdate(key, sideEffectRequest.summary());
        if (savedNow && faultSimulator.chance(fakeProperties.getCrmSaveThenErrorRate())) {
            sideEffectStore.countCrmSaveThenError();
            throw new FaultException(HttpStatus.INTERNAL_SERVER_ERROR, "SAVED_THEN_ERROR");
        }
        return Map.of("duplicate", !savedNow);
    }

    /** Records each delivery by Idempotency-Key and counts duplicates (receivers can drop them by key). */
    @PostMapping("/webhook/send")
    public Map<String, Object> sendWebhook(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                           @RequestBody SideEffectRequest sideEffectRequest) throws InterruptedException {
        fakeStats.countRequest("/webhook/send");
        String key = requireKey(idempotencyKey);
        faultSimulator.simulateExternalSystemCall(fakeProperties.getWebhookSlowRate(), fakeProperties.getWebhookErrorRate());

        boolean duplicate = sideEffectStore.recordWebhook(key);
        return Map.of("duplicate", duplicate);
    }

    /** The Idempotency-Key header; 400 if it is missing. */
    private String requireKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new FaultException(HttpStatus.BAD_REQUEST, "MISSING_IDEMPOTENCY_KEY");
        }
        return idempotencyKey.trim();
    }
}
