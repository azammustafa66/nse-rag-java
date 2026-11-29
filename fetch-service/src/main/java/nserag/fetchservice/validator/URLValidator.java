package nserag.fetchservice.validator;

import nserag.fetchservice.exception.DisallowedUrlException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

@Component
public class URLValidator {

    private static final Set<String> ALLOWED_HOSTS = Set.of("www.nseindia.in", "www.nseindia.com", "nsearchives.nseindia.in", "nsearchives.nseindia.com", "www.bseindia.com");

    public URI validate(String url) {
        if (url == null || url.isBlank()) {
            throw new DisallowedUrlException("URL cannot be blank");
        }

        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new DisallowedUrlException("Invalid URL " + url);
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new DisallowedUrlException("Only HTTPS URLs are allowed " + url);
        }

        String host = uri.getHost();
        if (host == null || !ALLOWED_HOSTS.contains(host.toLowerCase(Locale.ROOT))) {
            throw new DisallowedUrlException("Downloads are only allowed from NSE/BSE, not: " + url);
        }

        return uri;
    }
}
