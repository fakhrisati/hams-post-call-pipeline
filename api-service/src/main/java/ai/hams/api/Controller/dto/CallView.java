package ai.hams.api.Controller.dto;

import java.time.Instant;
import java.util.List;

/** Answer of GET /calls/{callId}; completedAt is set only when the call is finished. */
public record CallView(
        long callId,
        long tenantId,
        String status,
        int scoringVersion,
        String transcript,
        String summary,
        Integer score,
        Instant createdAt,
        Instant completedAt,
        List<StepView> steps) {
}
