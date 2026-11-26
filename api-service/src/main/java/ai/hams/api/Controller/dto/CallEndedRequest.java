package ai.hams.api.Controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

/** Body of POST /calls/ended; every field is required. */
public record CallEndedRequest(
        @NotNull @Positive Long callId,
        @NotNull @Positive Long tenantId,
        @NotBlank String recordingLink,
        @NotNull Instant callEndedAt) {
}
