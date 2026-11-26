package ai.hams.fakeservices.model;

/** Request bodies of the fake-service endpoints. */
public class StepRequests {

    /** Body of POST /transcribe. */
    public record TranscribeRequest(
            Long callId,
            Long tenantId,
            String recordingLink,
            String idempotencyKey
    ) {}

    /** Body of POST /llm/summarize and /llm/score. */
    public record LlmRequest(
            Long callId,
            Long tenantId,
            String transcript,
            Integer version,
            String idempotencyKey
    ) {}

    /** Body of POST /crm/update and /webhook/send. */
    public record SideEffectRequest(
            Long callId,
            Long tenantId,
            Integer version,
            String status,
            String summary,
            Integer score,
            String idempotencyKey
    ) {}

    /** Body of POST /admin/config; null fields are left unchanged. */
    public record AdminConfigRequest(
            Long minDelayMs,
            Long maxDelayMs,
            Double errorRate,
            Double rateLimit429Rate
    ) {}


}
