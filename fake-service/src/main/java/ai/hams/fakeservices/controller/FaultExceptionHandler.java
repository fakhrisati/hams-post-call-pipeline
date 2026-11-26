package ai.hams.fakeservices.controller;

import ai.hams.fakeservices.service.FaultException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns a {@link FaultException} into its HTTP status with {@code {"reason": ...}}; 429 also gets Retry-After. */
@RestControllerAdvice
public class FaultExceptionHandler {

    /** Builds the error answer for a FaultException. */
    @ExceptionHandler(FaultException.class)
    public ResponseEntity<Map<String, String>> handleFault(FaultException faultException) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(faultException.getStatus());
        if (faultException.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
            response.header("Retry-After", "1");
        }
        return response.body(Map.of("reason", faultException.getReason()));
    }
}
