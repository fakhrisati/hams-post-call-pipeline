package ai.hams.fakeservices.service;

import org.springframework.http.HttpStatus;

/** An error response the fake service sends on purpose (429, 500, 503, 504). */
public class FaultException extends RuntimeException {

    private final HttpStatus status;
    private final String reason;

    /** Creates the error with its HTTP status and reason. */
    public FaultException(HttpStatus status, String reason) {
        super(reason);
        this.status = status;
        this.reason = reason;
    }

    /** The HTTP status to answer with. */
    public HttpStatus getStatus() {
        return status;
    }

    /** The reason sent in the body, e.g. LIMIT_EXCEEDED. */
    public String getReason() {
        return reason;
    }
}
