package ai.hams.api.model;

/** Overall status of a call: PROCESSING until every step of the active version is finished. */
public enum CallStatus {
    PROCESSING, COMPLETED, PARTIAL_FAILURE, FAILED;

    /** True when the call is no longer being processed. */
    public boolean isFinal() {
        return this != PROCESSING;
    }
}
