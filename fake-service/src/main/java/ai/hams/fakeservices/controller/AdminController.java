package ai.hams.fakeservices.controller;

import ai.hams.fakeservices.config.FakeProperties;
import ai.hams.fakeservices.model.StepRequests.AdminConfigRequest;
import ai.hams.fakeservices.service.FakeStats;
import ai.hams.fakeservices.service.ProviderLimitTracker;
import ai.hams.fakeservices.service.SideEffectStore;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Stats for the load test (limitExceeded429 must stay 0 if the pipeline's limiter works), reset and config. */
@RestController
public class AdminController {

    private final FakeProperties fakeProperties;
    private final FakeStats fakeStats;
    private final ProviderLimitTracker providerLimitTracker;
    private final SideEffectStore sideEffectStore;

    /** Creates the controller with the settings, counters, limit tracker and side-effect store. */
    public AdminController(FakeProperties fakeProperties, FakeStats fakeStats,
                           ProviderLimitTracker providerLimitTracker, SideEffectStore sideEffectStore) {
        this.fakeProperties = fakeProperties;
        this.fakeStats = fakeStats;
        this.providerLimitTracker = providerLimitTracker;
        this.sideEffectStore = sideEffectStore;
    }

    /** GET /admin/stats: every counter and the highest provider load seen. */
    @GetMapping("/admin/stats")
    public Map<String, Object> stats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("requestsByEndpoint", fakeStats.requestsByEndpoint());
        stats.put("providerInFlightNow", providerLimitTracker.inFlight());
        stats.put("providerMaxInFlight", providerLimitTracker.maxInFlightSeen());
        stats.put("providerMaxPerMinute", providerLimitTracker.maxPerMinuteSeen());
        stats.put("limitExceeded429", fakeStats.limitExceeded429());
        stats.put("injected429", fakeStats.injected429());
        stats.put("injectedErrors", fakeStats.injectedErrors());
        stats.put("timeouts", fakeStats.timeouts());
        stats.put("slowResponses", fakeStats.slowResponses());
        stats.put("downtimeRejections", fakeStats.downtimeRejections());
        stats.put("crmUniqueKeys", sideEffectStore.crmUniqueKeys());
        stats.put("crmDuplicatesSuppressed", sideEffectStore.crmDuplicatesSuppressed());
        stats.put("crmSaveThenError", sideEffectStore.crmSaveThenError());
        stats.put("webhookUniqueKeys", sideEffectStore.webhookUniqueKeys());
        stats.put("webhookDuplicates", sideEffectStore.webhookDuplicates());
        return stats;
    }

    /** POST /admin/reset: clears counters and stored side effects; answers 204. */
    @PostMapping("/admin/reset")
    public ResponseEntity<Void> reset() {
        fakeStats.reset();
        providerLimitTracker.reset();
        sideEffectStore.reset();
        return ResponseEntity.noContent().build();
    }

    /** Changes latency and provider fault rates at runtime, e.g. for a quick local run. */
    @PostMapping("/admin/config")
    public Map<String, Object> updateConfig(@RequestBody AdminConfigRequest adminConfigRequest) {
        if (adminConfigRequest.minDelayMs() != null) {
            fakeProperties.setMinDelayMs(Math.max(0L, adminConfigRequest.minDelayMs()));
        }
        if (adminConfigRequest.maxDelayMs() != null) {
            fakeProperties.setMaxDelayMs(Math.max(0L, adminConfigRequest.maxDelayMs()));
        }
        if (adminConfigRequest.errorRate() != null) {
            fakeProperties.setErrorRate(clampRate(adminConfigRequest.errorRate()));
        }
        if (adminConfigRequest.rateLimit429Rate() != null) {
            fakeProperties.setRateLimit429Rate(clampRate(adminConfigRequest.rateLimit429Rate()));
        }
        return Map.of(
                "minDelayMs", fakeProperties.getMinDelayMs(),
                "maxDelayMs", fakeProperties.getMaxDelayMs(),
                "errorRate", fakeProperties.getErrorRate(),
                "rateLimit429Rate", fakeProperties.getRateLimit429Rate());
    }

    /** Keeps a rate between 0 and 1. */
    private double clampRate(double rate) {
        return Math.max(0.0, Math.min(1.0, rate));
    }
}
