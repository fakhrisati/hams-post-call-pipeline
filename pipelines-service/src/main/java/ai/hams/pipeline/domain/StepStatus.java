package ai.hams.pipeline.domain;

/** Status of one step row: PENDING (waiting for earlier steps), READY, IN_PROGRESS, COMPLETED or FAILED. */
public enum StepStatus {
    PENDING,
    READY,
    IN_PROGRESS,
    COMPLETED,
    FAILED
}
