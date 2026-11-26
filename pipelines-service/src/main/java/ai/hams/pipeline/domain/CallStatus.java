package ai.hams.pipeline.domain;

/** Overall status of a call: PROCESSING until every step of the active version is finished. */
public enum CallStatus {
    PROCESSING,
    COMPLETED,
    PARTIAL_FAILURE,
    FAILED
}
