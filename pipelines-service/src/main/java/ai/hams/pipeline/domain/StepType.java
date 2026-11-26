package ai.hams.pipeline.domain;

/** The five pipeline steps of a call. */
public enum StepType {
   TRANSCRIBE,
    SUMMARIZE,
    SCORE,
    CRM,
    WEBHOOK
}
