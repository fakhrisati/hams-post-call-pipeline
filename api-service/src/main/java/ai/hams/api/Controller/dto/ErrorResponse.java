package ai.hams.api.Controller.dto;

import java.util.List;

/** JSON body of every error answer. */
public record ErrorResponse(String error, List<String> details) {
    /** An error with no details. */
    public static ErrorResponse of(String error) {
        return new ErrorResponse(error, List.of());
    }
}
