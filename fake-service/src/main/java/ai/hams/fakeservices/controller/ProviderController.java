package ai.hams.fakeservices.controller;

import ai.hams.fakeservices.model.StepRequests.LlmRequest;
import ai.hams.fakeservices.model.StepRequests.TranscribeRequest;
import ai.hams.fakeservices.service.FakeStats;
import ai.hams.fakeservices.service.FaultException;
import ai.hams.fakeservices.service.FaultSimulator;
import ai.hams.fakeservices.service.ProviderLimitTracker;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Fake speech and LLM provider. All three endpoints share one account limit (50 at a time, 1,000 a minute). */
@RestController
public class ProviderController {

    private final ProviderLimitTracker providerLimitTracker;
    private final FaultSimulator faultSimulator;
    private final FakeStats fakeStats;

    /** Creates the controller with the limit tracker, fault simulator and counters. */
    public ProviderController(ProviderLimitTracker providerLimitTracker, FaultSimulator faultSimulator,
                              FakeStats fakeStats) {
        this.providerLimitTracker = providerLimitTracker;
        this.faultSimulator = faultSimulator;
        this.fakeStats = fakeStats;
    }

    /** POST /transcribe: a fake transcript after the simulated delay and faults. */
    @PostMapping("/transcribe")
    public Map<String, Object> transcribe(@RequestBody TranscribeRequest transcribeRequest) throws InterruptedException {
        runProviderRequest("/transcribe");
        return Map.of("transcript", "Synthetic transcript for call " + transcribeRequest.callId());
    }

    /** POST /llm/summarize: a fake summary after the simulated delay and faults. */
    @PostMapping("/llm/summarize")
    public Map<String, Object> summarize(@RequestBody LlmRequest llmRequest) throws InterruptedException {
        runProviderRequest("/llm/summarize");
        return Map.of("summary", "Summary for call " + llmRequest.callId());
    }

    /** POST /llm/score: a random score 50-100 after the simulated delay and faults. */
    @PostMapping("/llm/score")
    public Map<String, Object> score(@RequestBody LlmRequest llmRequest) throws InterruptedException {
        runProviderRequest("/llm/score");
        return Map.of("score", ThreadLocalRandom.current().nextInt(50, 101));
    }

    /** Checks the account limits, then simulates latency and faults while the request counts as in flight. */
    private void runProviderRequest(String endpoint) throws InterruptedException {
        fakeStats.countRequest(endpoint);
        if (!providerLimitTracker.tryStart()) {
            fakeStats.countLimitExceeded429();
            throw new FaultException(HttpStatus.TOO_MANY_REQUESTS, "LIMIT_EXCEEDED");
        }
        try {
            faultSimulator.simulateProviderCall();
        } finally {
            providerLimitTracker.finish();
        }
    }
}
