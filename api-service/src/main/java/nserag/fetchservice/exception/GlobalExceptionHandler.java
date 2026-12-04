package nserag.fetchservice.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NSEAccessDeniedException.class)
    public ProblemDetail handleNSEAccessDeniedException(NSEAccessDeniedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    @ExceptionHandler(InvalidDocumentException.class)
    public ProblemDetail handleInvalidDocumentException(InvalidDocumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleBadInput(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(HttpStatusCodeException.class)
    public ProblemDetail handleUpstreamError(HttpStatusCodeException e) {
        log.warn("NSE returned {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "NSE returned " + e.getStatusCode().value());
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ProblemDetail handleUnreachable(ResourceAccessException e) {
        // 503: "the service we depend on is unavailable right now".
        log.warn("NSE server unavailable");
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Could not reach NSE: " + e.getMessage());
    }

    @ExceptionHandler(DisallowedUrlException.class)
    public ProblemDetail handleDisallowedUrl(DisallowedUrlException e) {
        // 400, not 502: the CALLER asked for a URL we don't allow.
        // NSE wasn't involved at all, because we never sent the request.
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(UpstreamErrorException.class)
    public ProblemDetail handleUpstreamErrorStatus(UpstreamErrorException e) {
        log.warn(e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "NSE returned " + e.getStatus());
    }

    @ExceptionHandler(ReportNotFoundException.class)
    public ProblemDetail handleReportNotFound(ReportNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
