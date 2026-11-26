package ai.hams.api.Controller.dto;

import java.time.Instant;

/** One step row as shown in GET /calls/{callId}. */
public record StepView(
        String stepType,
        int version,
        String status,
        int attempts,
        String lastError,
        Instant nextRunAt,
        Instant updatedAt) {
}
