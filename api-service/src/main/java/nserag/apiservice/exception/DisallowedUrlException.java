package nserag.apiservice.exception;

public class DisallowedUrlException extends RuntimeException {

    public DisallowedUrlException(String message) {
        super(message);
    }
}