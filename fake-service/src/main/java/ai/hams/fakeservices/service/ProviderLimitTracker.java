package ai.hams.fakeservices.service;

import ai.hams.fakeservices.config.FakeProperties;
import java.util.ArrayDeque;
import org.springframework.stereotype.Component;

/**
 * The provider account limits that all tenants share: at most {@code max-in-flight} requests at the
 * same time and {@code max-per-minute} requests started in any 60 s. A request over a limit gets
 * 429 LIMIT_EXCEEDED. It also records the highest values seen, so a load test can prove the
 * pipeline stayed under the limits.
 */
@Component
public class ProviderLimitTracker {

    private static final long WINDOW_MS = 60_000;

    private final FakeProperties fakeProperties;
    private final ArrayDeque<Long> startTimesInWindow = new ArrayDeque<>();
    private int inFlight;
    private int maxInFlightSeen;
    private int maxPerMinuteSeen;

    /** Creates the tracker with the limit settings. */
    public ProviderLimitTracker(FakeProperties fakeProperties) {
        this.fakeProperties = fakeProperties;
    }

    /** @return false if the request is over a limit (and limits are enforced); then it is not counted */
    public synchronized boolean tryStart() {
        long now = System.currentTimeMillis();
        while (!startTimesInWindow.isEmpty() && startTimesInWindow.peekFirst() <= now - WINDOW_MS) {
            startTimesInWindow.pollFirst();
        }
        boolean overLimit = inFlight >= fakeProperties.getMaxInFlight()
                || startTimesInWindow.size() >= fakeProperties.getMaxPerMinute();
        if (overLimit && fakeProperties.isEnforceProviderLimits()) {
            return false;
        }
        inFlight++;
        startTimesInWindow.addLast(now);
        maxInFlightSeen = Math.max(maxInFlightSeen, inFlight);
        maxPerMinuteSeen = Math.max(maxPerMinuteSeen, startTimesInWindow.size());
        return true;
    }

    /** A provider request ended; it no longer counts as in flight. */
    public synchronized void finish() {
        inFlight--;
    }

    /** Provider requests running now. */
    public synchronized int inFlight() {
        return inFlight;
    }

    /** Highest number of provider requests at the same time since the last reset. */
    public synchronized int maxInFlightSeen() {
        return maxInFlightSeen;
    }

    /** Highest number of provider requests in any 60 s since the last reset. */
    public synchronized int maxPerMinuteSeen() {
        return maxPerMinuteSeen;
    }

    /** Clears the highest values seen; requests running now keep counting. */
    public synchronized void reset() {
        maxInFlightSeen = inFlight;
        maxPerMinuteSeen = 0;
        startTimesInWindow.clear();
    }
}
