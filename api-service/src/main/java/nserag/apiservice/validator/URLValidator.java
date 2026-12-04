package nserag.apiservice.validator;

import java.net.URI;
import nserag.apiservice.exception.DisallowedUrlException;
import org.springframework.stereotype.Component;

/** Only allow SEC EDGAR archive files; validate redirects with the same rules. */
@Component
public class URLValidator {
    /** Validates an initial or redirected SEC archive URL before an HTTP request. */
    public URI validate(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !"www.sec.gov".equalsIgnoreCase(uri.getHost())
                    || uri.getUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)
                    || uri.getQuery() != null || uri.getFragment() != null
                    || !uri.getPath().matches("/Archives/edgar/data/[0-9]+/(?:[0-9]{18}/[A-Za-z0-9._-]+|[0-9]{10}-[0-9]{2}-[0-9]{6}\\.txt)"))
                throw new DisallowedUrlException("Only SEC EDGAR filing URLs are allowed");
            return uri;
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new DisallowedUrlException("Invalid SEC filing URL");
        }
    }
}
