package ai.hams.fakeservices.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/** Counters shown by GET /admin/stats. */
@Component
public class FakeStats {

    private final ConcurrentHashMap<String, AtomicLong> requestsByEndpoint = new ConcurrentHashMap<>();
    private final AtomicLong limitExceeded429 = new AtomicLong();
    private final AtomicLong injected429 = new AtomicLong();
    private final AtomicLong injectedErrors = new AtomicLong();
    private final AtomicLong timeouts = new AtomicLong();
    private final AtomicLong downtimeRejections = new AtomicLong();
    private final AtomicLong slowResponses = new AtomicLong();

    /** Counts one request to this endpoint. */
    public void countRequest(String endpoint) {
        requestsByEndpoint.computeIfAbsent(endpoint, key -> new AtomicLong()).incrementAndGet();
    }

    /** Counts a 429 because the pipeline went over the account limits. */
    public void countLimitExceeded429() {
        limitExceeded429.incrementAndGet();
    }

    /** Counts a random 429 injected on purpose. */
    public void countInjected429() {
        injected429.incrementAndGet();
    }

    /** Counts an injected 500/503. */
    public void countInjectedError() {
        injectedErrors.incrementAndGet();
    }

    /** Counts a provider call that hung. */
    public void countTimeout() {
        timeouts.incrementAndGet();
    }

    /** Counts a CRM/webhook call rejected during downtime. */
    public void countDowntimeRejection() {
        downtimeRejections.incrementAndGet();
    }

    /** Counts a slow CRM/webhook answer. */
    public void countSlowResponse() {
        slowResponses.incrementAndGet();
    }

    /** A copy of the request counts per endpoint. */
    public Map<String, Long> requestsByEndpoint() {
        Map<String, Long> snapshot = new ConcurrentHashMap<>();
        requestsByEndpoint.forEach((endpoint, count) -> snapshot.put(endpoint, count.get()));
        return snapshot;
    }

    /** Number of limit-exceeded 429s (must stay 0). */
    public long limitExceeded429() {
        return limitExceeded429.get();
    }

    /** Number of injected 429s. */
    public long injected429() {
        return injected429.get();
    }

    /** Number of injected 500/503s. */
    public long injectedErrors() {
        return injectedErrors.get();
    }

    /** Number of hanging provider calls. */
    public long timeouts() {
        return timeouts.get();
    }

    /** Number of calls rejected during downtime. */
    public long downtimeRejections() {
        return downtimeRejections.get();
    }

    /** Number of slow CRM/webhook answers. */
    public long slowResponses() {
        return slowResponses.get();
    }

    /** Sets every counter back to 0. */
    public void reset() {
        requestsByEndpoint.clear();
        limitExceeded429.set(0);
        injected429.set(0);
        injectedErrors.set(0);
        timeouts.set(0);
        downtimeRejections.set(0);
        slowResponses.set(0);
    }
}
