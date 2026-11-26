package ai.hams.api.Controller.dto;

/** Answer of POST /calls/ended; created is false when the call already existed. */
public record CallEndedResponse(long callId, String status, boolean created) {
}
