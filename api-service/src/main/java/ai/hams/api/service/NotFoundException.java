package ai.hams.api.service;

/** Thrown when a requested call does not exist; answered with 404. */
public class NotFoundException extends RuntimeException {
    /** Creates the exception with the message shown to the client. */
    public NotFoundException(String message) {
        super(message);
    }
}
