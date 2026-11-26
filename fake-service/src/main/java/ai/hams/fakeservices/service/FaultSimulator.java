package ai.hams.fakeservices.service;

import ai.hams.fakeservices.config.FakeProperties;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Latency and failures, the way a real provider, CRM or webhook receiver would behave. */
@Component
public class FaultSimulator {

    private final FakeProperties fakeProperties;
    private final FakeStats fakeStats;

    /** Creates the simulator with the settings and counters. */
    public FaultSimulator(FakeProperties fakeProperties, FakeStats fakeStats) {
        this.fakeProperties = fakeProperties;
        this.fakeStats = fakeStats;
    }

    /**
     * Provider call: sometimes hangs and then answers 504 (the client should have timed out by
     * then), otherwise waits 1 to 20 s and sometimes answers 429 or 500/503.
     */
    public void simulateProviderCall() throws InterruptedException {
        if (chance(fakeProperties.getTimeoutRate())) {
            fakeStats.countTimeout();
            Thread.sleep(fakeProperties.getTimeoutDelayMs());
            throw new FaultException(HttpStatus.GATEWAY_TIMEOUT, "TIMEOUT");
        }
        sleepBetween(fakeProperties.getMinDelayMs(), fakeProperties.getMaxDelayMs());
        if (chance(fakeProperties.getRateLimit429Rate())) {
            fakeStats.countInjected429();
            throw new FaultException(HttpStatus.TOO_MANY_REQUESTS, "INJECTED");
        }
        if (chance(fakeProperties.getErrorRate())) {
            throwRandomServerError();
        }
    }

    /** CRM or webhook call: may be down, slow, or answer 500 (nothing is saved in that case). */
    public void simulateExternalSystemCall(double slowRate, double errorRate) throws InterruptedException {
        if (isDown()) {
            fakeStats.countDowntimeRejection();
            throw new FaultException(HttpStatus.SERVICE_UNAVAILABLE, "DOWN");
        }
        sleepBetween(fakeProperties.getSideEffectMinDelayMs(), fakeProperties.getSideEffectMaxDelayMs());
        if (chance(slowRate)) {
            fakeStats.countSlowResponse();
            Thread.sleep(fakeProperties.getSlowDelayMs());
        }
        if (chance(errorRate)) {
            throwRandomServerError();
        }
    }

    /** True with the given probability (0 to 1). */
    public boolean chance(double rate) {
        return ThreadLocalRandom.current().nextDouble() < rate;
    }

    /** Down for the first downtime-duration-seconds of every downtime-period-seconds. */
    private boolean isDown() {
        long periodSeconds = fakeProperties.getDowntimePeriodSeconds();
        if (periodSeconds <= 0) {
            return false;
        }
        long secondInPeriod = (System.currentTimeMillis() / 1000) % periodSeconds;
        return secondInPeriod < fakeProperties.getDowntimeDurationSeconds();
    }

    /** Throws 500 or 503, half the time each. */
    private void throwRandomServerError() {
        fakeStats.countInjectedError();
        HttpStatus status = chance(0.5) ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.SERVICE_UNAVAILABLE;
        throw new FaultException(status, "INJECTED_ERROR");
    }

    /** Sleeps a random time between minMs and maxMs. */
    private void sleepBetween(long minMs, long maxMs) throws InterruptedException {
        long delayMs = maxMs > minMs ? ThreadLocalRandom.current().nextLong(minMs, maxMs + 1) : minMs;
        if (delayMs > 0) {
            Thread.sleep(delayMs);
        }
    }
}
