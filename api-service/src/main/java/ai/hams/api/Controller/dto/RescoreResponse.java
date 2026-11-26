package ai.hams.api.Controller.dto;

/** Answer of the re-score endpoint: how many calls were queued and how many were skipped. */
public record RescoreResponse(long tenantId, int queued, Skipped skipped) {
    /** Calls skipped: still in progress, or finished without a transcript. */
    public record Skipped(int inProgress, int noTranscript) {
    }
}
