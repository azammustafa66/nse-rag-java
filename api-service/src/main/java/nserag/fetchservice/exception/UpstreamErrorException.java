package nserag.fetchservice.exception;

import lombok.Getter;

@Getter
public class UpstreamErrorException extends RuntimeException {

    private final int status;

    public UpstreamErrorException(int status, String url) {
        super("Upstream returned " + status + " for " + url);
        this.status = status;
    }
}