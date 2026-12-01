package nserag.fetchservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nserag.fetchservice.config.NSEProperties;
import nserag.fetchservice.dto.DownloadResult;
import nserag.fetchservice.exception.DisallowedUrlException;
import nserag.fetchservice.exception.InvalidDocumentException;
import nserag.fetchservice.exception.NSEAccessDeniedException;
import nserag.fetchservice.exception.UpstreamErrorException;
import nserag.fetchservice.validator.URLValidator;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
@Slf4j
public class FetchService {

    private final RestClient client;
    private final URLValidator validator;
    private final NSEProperties props;

    private static final byte[] PDF_MARKER = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_REDIRECTS = 5;

    public DownloadResult download(String url) {
        URI uri = validator.validate(url);
        byte[] content = fetchFollowingRedirects(uri);

        if (content.length == 0) {
            throw new InvalidDocumentException("Empty Response from " + url);
        }
        if (!looksLikePDF(content)) {
            throw new InvalidDocumentException("Not a PDF " + url);
        }

        String hash = sha256(content);
        Path file = save(hash, content);
        return new DownloadResult(file.toString(), content.length, hash);
    }

    private boolean looksLikePDF(byte[] content) {
        int searchLimit = Math.min(content.length, 1024);

        for (int i = 0; i + PDF_MARKER.length <= searchLimit; i++) {
            boolean matches = true;
            for (int j = 0; j < PDF_MARKER.length; j++) {
                if (content[i + j] != PDF_MARKER[j]) {
                    matches = false;
                    break;
                }
            }
            if (matches) return true;
        }

        return false;
    }

    private String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    private Path save(String hash, byte[] content) {
        Path temp = null;

        try {
            Path folder = props.storageDir();
            Files.createDirectories(folder);
            Path file = folder.resolve(hash + ".pdf");

            if (Files.exists(file)) return file;

            temp = Files.createTempFile(folder, hash, ".part");
            Files.write(temp, content);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save file for hash " + hash, e);
        } finally {
            try {
                if (temp != null) Files.deleteIfExists(temp);
            } catch (IOException ignored) {

            }
        }
    }

    private byte[] fetchFollowingRedirects(URI start) {
        URI current = start;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            final URI target = current;
            FetchResult result = client.get()
                    .uri(target)
                    .exchange((request, response) -> {
                        HttpStatusCode status = response.getStatusCode();
                        if (status.value() == 401 || status.value() == 403) {
                            throw new NSEAccessDeniedException("NSE denied access : " + status + " for " + target);
                        }
                        if (status.is3xxRedirection()) {
                            String location = response.getHeaders().getFirst("Location");
                            if (location == null) {
                                throw new InvalidDocumentException("Redirect without a location header from " + target);
                            }

                            URI next = target.resolve(location);
                            try {
                                validator.validate(next.toString());
                            } catch (DisallowedUrlException e) {
                                throw new InvalidDocumentException("Disallowed URL " + next);
                            }

                            log.info("Following redirect from " + target + " to " + next);
                            return FetchResult.redirect(next);
                        }

                        if (status.isError()) {
                            throw new UpstreamErrorException(status.value(), target.toString());
                        }

                        return FetchResult.parse(response.getBody().readAllBytes());
                    });

            if (result.body() != null) {
                return result.body();
            }
            current = result.redirectTo();
        }

        throw new InvalidDocumentException("Too many redirects " + start);
    }

    private record FetchResult(byte[] body, URI redirectTo) {
        static FetchResult parse(byte[] body) {
            return new FetchResult(body, null);
        }

        static FetchResult redirect(URI next) {
            return new FetchResult(null, next);
        }
    }
}