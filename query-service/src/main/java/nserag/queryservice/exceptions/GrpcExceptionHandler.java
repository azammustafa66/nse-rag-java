package nserag.queryservice.exceptions;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Slf4j
public class GrpcExceptionHandler {

    /**
     * Turns a gRPC failure from the retrieval service into an RFC 9457
     * response.
     *
     * <p>Only statuses the retrieval service sets deliberately carry their
     * description through to the client. Anything else gets a generic
     * message, because an unexpected description may hold a Python
     * traceback fragment.
     */
    @ExceptionHandler(StatusRuntimeException.class)
    ProblemDetail handle(StatusRuntimeException ex) {
        Status.Code code = ex.getStatus().getCode();
        HttpStatus http = switch (code) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case DEADLINE_EXCEEDED -> HttpStatus.GATEWAY_TIMEOUT;
            case RESOURCE_EXHAUSTED -> HttpStatus.TOO_MANY_REQUESTS;
            case UNIMPLEMENTED -> HttpStatus.NOT_IMPLEMENTED;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };

        log.warn("retrieval call failed: {}", code, ex);

        boolean ownMessage = code == Status.Code.NOT_FOUND || code == Status.Code.INVALID_ARGUMENT;
        String upstream = ex.getStatus().getDescription();

        if (ownMessage) {
            log.debug("retrieval rejected the call: {} - {}", code, upstream);
        } else {
            log.warn("retrieval call failed: {}", code, ex);
        }

        String detail = ownMessage && upstream != null ? upstream : "The retrieval service couldn't complete the request";
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(http, detail);
        problem.setTitle(ownMessage ? "Request rejected" : "Retrieval unavailable");
        problem.setProperty("grpcStatus", code.name());
        return problem;
    }
}