package ai.hams.api.Controller;

import ai.hams.api.Controller.dto.ErrorResponse;
import ai.hams.api.service.NotFoundException;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns exceptions into JSON error answers with the right HTTP status. */
@RestControllerAdvice
public class ApiExceptionHandler {

    /** 400 with the list of invalid fields when request validation fails. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse invalid(MethodArgumentNotValidException e) {
        List<String> details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage()).sorted().toList();
        return new ErrorResponse("validation failed", details);
    }

    /** 400 when the body is not valid JSON or a path value has the wrong type. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse unreadable(Exception e) {
        return new ErrorResponse("invalid request", List.of(e.getMessage()));
    }

    /** 404 when the call does not exist. */
    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse notFound(NotFoundException e) {
        return ErrorResponse.of(e.getMessage());
    }
}
