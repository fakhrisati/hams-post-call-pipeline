package ai.hams.pipeline.client;

/** A failed call to fake-service, with what the retry logic needs to know about it. */
public class StepCallException extends RuntimeException {

    private final boolean retryable;
    private final boolean throttled;
    private final boolean timedOut;

    /** Creates the exception with the error message and how the retry logic should treat it. */
    public StepCallException(String message, boolean retryable, boolean throttled, boolean timedOut) {
        super(message);
        this.retryable = retryable;
        this.throttled = throttled;
        this.timedOut = timedOut;
    }

    /** 5xx, 429, timeout or connection error. Other 4xx answers are not retried. */
    public boolean isRetryable() {
        return retryable;
    }

    /** HTTP 429 from the provider. */
    public boolean isThrottled() {
        return throttled;
    }

    /** No answer within the timeout; the provider may still be working on the request. */
    public boolean isTimedOut() {
        return timedOut;
    }
}
